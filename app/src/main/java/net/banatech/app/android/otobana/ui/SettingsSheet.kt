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
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import net.banatech.app.android.otobana.R
import net.banatech.app.android.otobana.character.CharacterModel
import net.banatech.app.android.otobana.character.CharacterMotion
import net.banatech.app.android.otobana.settings.ColorPalette
import net.banatech.app.android.otobana.settings.VisualizerSettings
import net.banatech.app.android.otobana.settings.VisualizerStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: VisualizerSettings,
    onChange: ((VisualizerSettings) -> VisualizerSettings) -> Unit,
    onReset: () -> Unit,
    characterModel: CharacterModel?,
    characterMotion: CharacterMotion?,
    onSelectCharacterVariant: (String) -> Unit,
    onImportCharacter: () -> Unit,
    onImportCharacterMotion: () -> Unit,
    onDismiss: () -> Unit,
) {
    // シートの裏を暗くせず、シート自体も半透明にして、背景の変化を見ながら調整できるようにする
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        scrimColor = Color.Transparent,
        containerColor = Color.Black.copy(alpha = 0.6f),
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
            Text(stringResource(R.string.visualizer_settings), style = MaterialTheme.typography.titleLarge.withShadow())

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
                Text(stringResource(R.string.particles), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge.withShadow())
                Switch(checked = settings.particles, onCheckedChange = { v -> onChange { it.copy(particles = v) } })
            }

            SectionLabel(stringResource(R.string.character))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.show_character), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge.withShadow())
                Switch(
                    checked = settings.showCharacter,
                    enabled = characterModel != null,
                    onCheckedChange = { v -> onChange { it.copy(showCharacter = v) } },
                )
            }
            if (characterModel != null && characterModel.variants.size > 1) {
                Text(stringResource(R.string.character_variant), style = MaterialTheme.typography.bodyLarge.withShadow())
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    characterModel.variants.forEach { path ->
                        FilterChip(
                            selected = path == characterModel.path,
                            onClick = { onSelectCharacterVariant(path) },
                            label = { Text(path.toDisplayName()) },
                        )
                    }
                }
            }
            ImportRow(
                stringResource(R.string.character_model),
                characterModel?.path?.toDisplayName(),
                onImportCharacter,
            )
            ImportRow(stringResource(R.string.character_motion), characterMotion?.name, onImportCharacterMotion)

            TextButton(onClick = onReset, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.reset))
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Spacer(Modifier.height(4.dp))
    Text(text, style = MaterialTheme.typography.titleSmall.withShadow(), color = Color.White.copy(alpha = 0.9f))
}

private fun String.toDisplayName() = substringAfterLast('/').substringBeforeLast('.')

@Composable
private fun ImportRow(label: String, current: String?, onImport: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge.withShadow())
            Text(
                current ?: stringResource(R.string.not_imported),
                style = MaterialTheme.typography.bodyMedium.withShadow(),
                color = Color.White.copy(alpha = 0.8f),
            )
        }
        OutlinedButton(onClick = onImport) { Text(stringResource(R.string.import_zip)) }
    }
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
            style = MaterialTheme.typography.labelMedium.withShadow(),
            color = if (selected) Color.White else Color.White.copy(alpha = 0.75f),
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.bodyLarge.withShadow())
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

/** 透けた背景の明るい部分に重なっても読めるよう文字に影を付ける */
private fun TextStyle.withShadow() = copy(shadow = Shadow(Color.Black, blurRadius = 8f))
