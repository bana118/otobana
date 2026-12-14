package net.banatech.app.android.otobana.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import net.banatech.app.android.otobana.R
import net.banatech.app.android.otobana.settings.ColorPalette
import net.banatech.app.android.otobana.settings.VisualizerSettings
import net.banatech.app.android.otobana.settings.VisualizerStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: VisualizerSettings,
    onChange: ((VisualizerSettings) -> VisualizerSettings) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    // シートの裏を暗くせず、シート自体も半透明にして、背景の変化を見ながら調整できるようにする
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        scrimColor = Color.Transparent,
        containerColor = Color.Black.copy(alpha = 0.45f),
        contentColor = Color.White,
        tonalElevation = 0.dp,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.visualizer_settings), style = MaterialTheme.typography.titleLarge)

            SectionLabel(stringResource(R.string.style))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VisualizerStyle.entries.forEach { style ->
                    FilterChip(
                        selected = settings.style == style,
                        onClick = { onChange { it.copy(style = style) } },
                        label = { Text(stringResource(style.label)) },
                    )
                }
            }

            SectionLabel(stringResource(R.string.palette))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ColorPalette.entries.forEach { palette ->
                    PaletteSwatch(
                        palette = palette,
                        hueShift = settings.hueShift,
                        selected = settings.palette == palette,
                        onClick = { onChange { it.copy(palette = palette) } },
                    )
                }
            }

            LabeledSlider(stringResource(R.string.hue_shift), settings.hueShift, 0f..360f) { v -> onChange { it.copy(hueShift = v) } }
            LabeledSlider(stringResource(R.string.color_cycle_speed), settings.colorCycleSpeed, 0f..3f) { v -> onChange { it.copy(colorCycleSpeed = v) } }
            LabeledSlider(stringResource(R.string.sensitivity), settings.sensitivity, 0.3f..2.5f) { v -> onChange { it.copy(sensitivity = v) } }
            LabeledSlider(stringResource(R.string.glow), settings.glow, 0f..1f) { v -> onChange { it.copy(glow = v) } }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.particles), Modifier.weight(1f))
                Switch(checked = settings.particles, onCheckedChange = { v -> onChange { it.copy(particles = v) } })
            }

            TextButton(onClick = onReset, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.reset))
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Spacer(Modifier.height(4.dp))
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun PaletteSwatch(palette: ColorPalette, hueShift: Float, selected: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick)) {
        Box(
            Modifier
                .size(44.dp)
                .border(2.dp, if (selected) Color.White else Color.Transparent, CircleShape)
                .padding(4.dp)
                .clip(CircleShape)
                .background(Brush.sweepGradient(palette.previewColors(hueShift))),
        )
        Text(
            stringResource(palette.label),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}
