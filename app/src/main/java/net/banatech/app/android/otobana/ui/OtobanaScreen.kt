package net.banatech.app.android.otobana.ui

import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import net.banatech.app.android.otobana.R
import net.banatech.app.android.otobana.audio.AnalyzerStatus
import net.banatech.app.android.otobana.audio.Volume
import net.banatech.app.android.otobana.character.CharacterModel
import net.banatech.app.android.otobana.character.CharacterMotion
import net.banatech.app.android.otobana.media.NowPlaying
import net.banatech.app.android.otobana.settings.VisualizerSettings

@Composable
fun OtobanaScreen(
    visualizerSettings: VisualizerSettings,
    onVisualizerSettingsChange: ((VisualizerSettings) -> VisualizerSettings) -> Unit,
    onVisualizerSettingsReset: () -> Unit,
    characterModel: CharacterModel?,
    characterMotion: CharacterMotion?,
    onSelectCharacterVariant: (String) -> Unit,
    onImportCharacter: () -> Unit,
    onImportCharacterMotion: () -> Unit,
    analyzerStatus: AnalyzerStatus,
    nowPlaying: NowPlaying?,
    volume: Volume,
    hasNotificationAccess: Boolean,
    hasRecordAudio: Boolean,
    onOpenNotificationSettings: () -> Unit,
    onRequestRecordAudio: () -> Unit,
    onSeek: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onVolumeChange: (Int) -> Unit,
) {
    var showSettings by remember { mutableStateOf(false) }

    // 背景のビジュアライザーとキャラクターは下のレイヤーに描くため、ここでは塗りつぶさない
    Box(Modifier.fillMaxSize()) {
        IconButton(
            onClick = { showSettings = true },
            modifier = Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(8.dp),
        ) {
            Icon(painterResource(R.drawable.ic_tune), stringResource(R.string.visualizer_settings), tint = Color.White.copy(alpha = 0.8f))
        }

        Column(
            Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(start = 16.dp, end = 64.dp, top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!hasNotificationAccess) {
                PermissionCard(stringResource(R.string.notification_access_required), stringResource(R.string.open_settings), onOpenNotificationSettings)
            }
            if (!hasRecordAudio) {
                PermissionCard(stringResource(R.string.record_audio_required), stringResource(R.string.grant), onRequestRecordAudio)
            }
            if (analyzerStatus is AnalyzerStatus.Error) {
                Text(stringResource(R.string.analyzer_error, analyzerStatus.message), color = Color(0xFFFF8A80), style = MaterialTheme.typography.bodySmall)
            }
        }

        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            NowPlayingPanel(nowPlaying, volume, onSeek, onPlayPause, onSkipNext, onSkipPrevious, onVolumeChange)
        }
    }

    if (showSettings) {
        SettingsSheet(
            settings = visualizerSettings,
            onChange = onVisualizerSettingsChange,
            onReset = onVisualizerSettingsReset,
            characterModel = characterModel,
            characterMotion = characterMotion,
            onSelectCharacterVariant = onSelectCharacterVariant,
            onImportCharacter = onImportCharacter,
            onImportCharacterMotion = onImportCharacterMotion,
            onDismiss = { showSettings = false },
        )
    }
}

@Composable
private fun PermissionCard(message: String, action: String, onClick: () -> Unit) {
    Surface(color = Color.Black.copy(alpha = 0.6f), shape = RoundedCornerShape(12.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(message, color = Color.White, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Button(onClick = onClick) { Text(action) }
        }
    }
}

@Composable
private fun NowPlayingPanel(
    nowPlaying: NowPlaying?,
    volume: Volume,
    onSeek: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onVolumeChange: (Int) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            nowPlaying?.albumArt?.let { art ->
                Image(
                    bitmap = art.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)),
                )
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = nowPlaying?.title?.ifEmpty { null } ?: stringResource(R.string.no_media),
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(),
                )
                Text(
                    text = nowPlaying?.artist ?: stringResource(R.string.no_media_hint),
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        if (nowPlaying != null && nowPlaying.durationMs > 0) {
            ProgressBar(nowPlaying, onSeek)
        }
        if (nowPlaying != null) {
            PlaybackControls(nowPlaying.isPlaying, onPlayPause, onSkipNext, onSkipPrevious)
            Spacer(Modifier.height(8.dp))
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.ic_volume),
                contentDescription = stringResource(R.string.volume),
                tint = Color.White.copy(alpha = 0.8f),
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Slider(
                value = volume.current.toFloat(),
                onValueChange = { onVolumeChange(it.toInt()) },
                valueRange = 0f..volume.max.toFloat().coerceAtLeast(1f),
                colors = sliderColors(),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ProgressBar(nowPlaying: NowPlaying, onSeek: (Long) -> Unit) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(nowPlaying.isPlaying) {
        while (nowPlaying.isPlaying) {
            now = SystemClock.elapsedRealtime()
            delay(250)
        }
    }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }

    val position = if (dragging) dragValue.toLong() else nowPlaying.currentPositionMs(now)
    Column {
        Slider(
            value = position.toFloat(),
            onValueChange = {
                dragging = true
                dragValue = it
            },
            onValueChangeFinished = {
                onSeek(dragValue.toLong())
                dragging = false
            },
            valueRange = 0f..nowPlaying.durationMs.toFloat(),
            colors = sliderColors(),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(position), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
            Text(formatTime(nowPlaying.durationMs), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun PlaybackControls(
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onSkipPrevious) {
            Icon(painterResource(R.drawable.ic_skip_previous), stringResource(R.string.skip_previous), tint = Color.White, modifier = Modifier.size(32.dp))
        }
        FilledIconButton(
            onClick = onPlayPause,
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White, contentColor = Color.Black),
            modifier = Modifier.size(64.dp),
        ) {
            Icon(
                painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                contentDescription = stringResource(if (isPlaying) R.string.pause else R.string.play),
                modifier = Modifier.size(36.dp),
            )
        }
        IconButton(onClick = onSkipNext) {
            Icon(painterResource(R.drawable.ic_skip_next), stringResource(R.string.skip_next), tint = Color.White, modifier = Modifier.size(32.dp))
        }
    }
}

@Composable
private fun sliderColors() = SliderDefaults.colors(
    thumbColor = Color.White,
    activeTrackColor = Color.White,
    inactiveTrackColor = Color.White.copy(alpha = 0.25f),
)

private fun formatTime(ms: Long): String {
    val totalSec = ms / 1000
    return "%d:%02d".format(totalSec / 60, totalSec % 60)
}
