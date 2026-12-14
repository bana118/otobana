package net.banatech.app.android.otobana

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import net.banatech.app.android.otobana.audio.AudioAnalyzer
import net.banatech.app.android.otobana.audio.VolumeMonitor
import net.banatech.app.android.otobana.character.CharacterModelStore
import net.banatech.app.android.otobana.character.CharacterWebView
import net.banatech.app.android.otobana.media.NowPlayingMonitor
import net.banatech.app.android.otobana.settings.VisualizerSettingsStore
import net.banatech.app.android.otobana.ui.OtobanaScreen
import net.banatech.app.android.otobana.ui.SettingsSheet
import net.banatech.app.android.otobana.ui.VisualizerBackground

class MainActivity : ComponentActivity() {
    private lateinit var nowPlayingMonitor: NowPlayingMonitor
    private lateinit var volumeMonitor: VolumeMonitor
    private lateinit var settingsStore: VisualizerSettingsStore
    private lateinit var characterModelStore: CharacterModelStore
    private lateinit var characterView: CharacterWebView
    private val audioAnalyzer = AudioAnalyzer()

    private val hasNotificationAccess = mutableStateOf(false)
    private val hasRecordAudio = mutableStateOf(false)

    private val recordAudioLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasRecordAudio.value = granted
        if (granted) audioAnalyzer.start()
    }

    private val characterModelLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val ok = characterModelStore.importModel(uri)
            if (!ok) Toast.makeText(this@MainActivity, R.string.import_character_model_failed, Toast.LENGTH_LONG).show()
        }
    }

    private val characterMotionLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val ok = characterModelStore.importMotion(uri)
            if (!ok) Toast.makeText(this@MainActivity, R.string.import_character_motion_failed, Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        nowPlayingMonitor = NowPlayingMonitor(this)
        volumeMonitor = VolumeMonitor(this)
        settingsStore = VisualizerSettingsStore(this)
        characterModelStore = CharacterModelStore(this)
        characterView = CharacterWebView(this, characterModelStore.modelDirectory, characterModelStore.motionDirectory)

        // WebViewはComposeの中に埋め込むと描画されないため、背景・キャラクター・操作UIの3層に分けて重ねる
        val root = FrameLayout(this)
        root.addView(ComposeView(this).apply { setContent { BackgroundLayer() } })
        root.addView(characterView)
        root.addView(ComposeView(this).apply { setContent { UiLayer() } })
        root.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop) layoutCharacter(bottom - top)
        }
        setContentView(root)

        observeCharacter()
    }

    // ビジュアライザーの中心（画面の高さの40%）に立たせる
    private fun layoutCharacter(height: Int) {
        characterView.layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, (height * 0.42f).toInt()).apply {
            topMargin = (height * 0.19f).toInt()
        }
    }

    private fun observeCharacter() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    settingsStore.settings.map { it.showCharacter }.distinctUntilChanged(),
                    characterModelStore.model,
                    characterModelStore.motion,
                ) { show, model, motion -> model.takeIf { show } to motion }.collect { (model, motion) ->
                    characterView.visibility = if (model != null) View.VISIBLE else View.GONE
                    if (model != null) characterView.load(model, motion)
                }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                nowPlayingMonitor.nowPlaying.collect(characterView::setNowPlaying)
            }
        }
    }

    @Composable
    private fun BackgroundLayer() {
        val visualizerSettings by settingsStore.settings.collectAsState()
        VisualizerBackground(audioAnalyzer.frame, visualizerSettings, Modifier.fillMaxSize().background(Color.Black))
    }

    @Composable
    private fun UiLayer() {
        val analyzerError by audioAnalyzer.error.collectAsState()
        val nowPlaying by nowPlayingMonitor.nowPlaying.collectAsState()
        val volume by volumeMonitor.volume.collectAsState()
        KeepScreenOn(enabled = nowPlaying?.isPlaying == true)
        MaterialTheme(colorScheme = darkColorScheme()) {
            OtobanaScreen(
                analyzerError = analyzerError,
                nowPlaying = nowPlaying,
                volume = volume,
                hasNotificationAccess = hasNotificationAccess.value,
                hasRecordAudio = hasRecordAudio.value,
                onOpenNotificationSettings = {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                },
                onRequestRecordAudio = { recordAudioLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                onSeek = nowPlayingMonitor::seekTo,
                onPlayPause = nowPlayingMonitor::togglePlayPause,
                onSkipNext = nowPlayingMonitor::skipToNext,
                onSkipPrevious = nowPlayingMonitor::skipToPrevious,
                onVolumeChange = volumeMonitor::setVolume,
                settingsSheet = { onDismiss -> CurrentSettingsSheet(onDismiss) },
            )
        }
    }

    @Composable
    private fun CurrentSettingsSheet(onDismiss: () -> Unit) {
        val visualizerSettings by settingsStore.settings.collectAsState()
        val characterModel by characterModelStore.model.collectAsState()
        val characterMotion by characterModelStore.motion.collectAsState()
        SettingsSheet(
            settings = visualizerSettings,
            onChange = settingsStore::update,
            onReset = settingsStore::reset,
            characterModel = characterModel,
            characterMotion = characterMotion,
            onSelectCharacterVariant = characterModelStore::selectVariant,
            // zipのMIMEタイプはファイルアプリによって異なるため、全ファイルから選ばせる
            onImportCharacter = { characterModelLauncher.launch(arrayOf("*/*")) },
            onImportCharacterMotion = { characterMotionLauncher.launch(arrayOf("*/*")) },
            onDismiss = onDismiss,
        )
    }

    override fun onStart() {
        super.onStart()
        volumeMonitor.start()
        characterView.onResume()
    }

    // 設定画面から戻ってきたときに権限を再確認できるようonResumeで開始する
    override fun onResume() {
        super.onResume()
        hasNotificationAccess.value = nowPlayingMonitor.hasPermission()
        hasRecordAudio.value = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        nowPlayingMonitor.start()
        if (hasRecordAudio.value) audioAnalyzer.start()
    }

    override fun onStop() {
        super.onStop()
        nowPlayingMonitor.stop()
        audioAnalyzer.stop()
        volumeMonitor.stop()
        characterView.onPause()
    }

    override fun onDestroy() {
        characterView.destroy()
        super.onDestroy()
    }
}

/** 再生中だけ画面を点けたままにし、一時停止中は端末の設定どおり消えるようにする */
@Composable
private fun KeepScreenOn(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        view.keepScreenOn = enabled
        onDispose { view.keepScreenOn = false }
    }
}
