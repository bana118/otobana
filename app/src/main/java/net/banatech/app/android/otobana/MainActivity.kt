package net.banatech.app.android.otobana

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import net.banatech.app.android.otobana.audio.AudioAnalyzer
import net.banatech.app.android.otobana.audio.VolumeMonitor
import net.banatech.app.android.otobana.media.NowPlayingMonitor
import net.banatech.app.android.otobana.settings.VisualizerSettingsStore
import net.banatech.app.android.otobana.ui.OtobanaScreen

class MainActivity : ComponentActivity() {
    private lateinit var nowPlayingMonitor: NowPlayingMonitor
    private lateinit var volumeMonitor: VolumeMonitor
    private lateinit var settingsStore: VisualizerSettingsStore
    private val audioAnalyzer = AudioAnalyzer()

    private val hasNotificationAccess = mutableStateOf(false)
    private val hasRecordAudio = mutableStateOf(false)

    private val recordAudioLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasRecordAudio.value = granted
        if (granted) audioAnalyzer.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        nowPlayingMonitor = NowPlayingMonitor(this)
        volumeMonitor = VolumeMonitor(this)
        settingsStore = VisualizerSettingsStore(this)

        setContent {
            val frame by audioAnalyzer.frame.collectAsState()
            val analyzerStatus by audioAnalyzer.status.collectAsState()
            val nowPlaying by nowPlayingMonitor.nowPlaying.collectAsState()
            val volume by volumeMonitor.volume.collectAsState()
            val visualizerSettings by settingsStore.settings.collectAsState()
            MaterialTheme(colorScheme = darkColorScheme()) {
                OtobanaScreen(
                    frame = frame,
                    visualizerSettings = visualizerSettings,
                    onVisualizerSettingsChange = settingsStore::update,
                    onVisualizerSettingsReset = settingsStore::reset,
                    analyzerStatus = analyzerStatus,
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
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        volumeMonitor.start()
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
    }
}
