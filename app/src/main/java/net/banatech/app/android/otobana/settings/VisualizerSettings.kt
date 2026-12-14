package net.banatech.app.android.otobana.settings

import android.content.Context
import androidx.annotation.StringRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import net.banatech.app.android.otobana.R

enum class VisualizerStyle(@StringRes val label: Int) {
    RADIAL(R.string.style_radial),
    SPECTRUM(R.string.style_spectrum),
    WAVE(R.string.style_wave),
    RINGS(R.string.style_rings),
}

/** keyはdancer側の踊りの名前と一致させる */
enum class DanceStyle(@StringRes val label: Int, val key: String) {
    GROOVE(R.string.dance_groove, "groove"),
    PENLIGHT(R.string.dance_penlight, "penlight"),
}

/** 色の並びは循環するグラデーションとして扱う */
enum class ColorPalette(@StringRes val label: Int, val colors: List<Long>) {
    RAINBOW(R.string.palette_rainbow, listOf(0xFFFF3B5C, 0xFFFFB13B, 0xFFE8FF3B, 0xFF3BFF8A, 0xFF3BD8FF, 0xFF5C3BFF, 0xFFE03BFF)),
    TEAL(R.string.palette_teal, listOf(0xFF39C5BB, 0xFF00E5FF, 0xFF7AFFE0, 0xFFFF5FA8)),
    SAKURA(R.string.palette_sakura, listOf(0xFFFF8FB8, 0xFFFFD1E3, 0xFFC59BFF, 0xFFFF5F9E)),
    SUNSET(R.string.palette_sunset, listOf(0xFFFFB347, 0xFFFF5E3A, 0xFFE0218A, 0xFF7B2FF7)),
    OCEAN(R.string.palette_ocean, listOf(0xFF0052D4, 0xFF4364F7, 0xFF6FB1FC, 0xFF00F5D4)),
    NEON(R.string.palette_neon, listOf(0xFFFF00E5, 0xFF00F0FF, 0xFFB6FF00)),
    MONO(R.string.palette_mono, listOf(0xFFFFFFFF, 0xFF9AA4B2)),
}

data class VisualizerSettings(
    val style: VisualizerStyle = VisualizerStyle.RADIAL,
    val palette: ColorPalette = ColorPalette.RAINBOW,
    /** パレット全体の色相をずらす角度（0〜360） */
    val hueShift: Float = 0f,
    /** 色が移り変わる速さ（0で固定） */
    val colorCycleSpeed: Float = 1f,
    /** 音への反応の大きさ */
    val sensitivity: Float = 1f,
    /** 光のにじみの強さ（0〜1） */
    val glow: Float = 0.6f,
    val particles: Boolean = true,
    val showCharacter: Boolean = true,
    val dance: DanceStyle = DanceStyle.GROOVE,
)

class VisualizerSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("visualizer_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<VisualizerSettings> = _settings.asStateFlow()

    fun update(transform: (VisualizerSettings) -> VisualizerSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit()
            .putString(KEY_STYLE, next.style.name)
            .putString(KEY_PALETTE, next.palette.name)
            .putFloat(KEY_HUE_SHIFT, next.hueShift)
            .putFloat(KEY_CYCLE_SPEED, next.colorCycleSpeed)
            .putFloat(KEY_SENSITIVITY, next.sensitivity)
            .putFloat(KEY_GLOW, next.glow)
            .putBoolean(KEY_PARTICLES, next.particles)
            .putBoolean(KEY_SHOW_CHARACTER, next.showCharacter)
            .putString(KEY_DANCE, next.dance.name)
            .apply()
    }

    fun reset() = update { VisualizerSettings(style = it.style, palette = it.palette, showCharacter = it.showCharacter, dance = it.dance) }

    private fun load(): VisualizerSettings {
        val default = VisualizerSettings()
        return VisualizerSettings(
            style = enumOrDefault(prefs.getString(KEY_STYLE, null), default.style),
            palette = enumOrDefault(prefs.getString(KEY_PALETTE, null), default.palette),
            hueShift = prefs.getFloat(KEY_HUE_SHIFT, default.hueShift),
            colorCycleSpeed = prefs.getFloat(KEY_CYCLE_SPEED, default.colorCycleSpeed),
            sensitivity = prefs.getFloat(KEY_SENSITIVITY, default.sensitivity),
            glow = prefs.getFloat(KEY_GLOW, default.glow),
            particles = prefs.getBoolean(KEY_PARTICLES, default.particles),
            showCharacter = prefs.getBoolean(KEY_SHOW_CHARACTER, default.showCharacter),
            dance = enumOrDefault(prefs.getString(KEY_DANCE, null), default.dance),
        )
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: default

    private companion object {
        const val KEY_STYLE = "style"
        const val KEY_PALETTE = "palette"
        const val KEY_HUE_SHIFT = "hue_shift"
        const val KEY_CYCLE_SPEED = "color_cycle_speed"
        const val KEY_SENSITIVITY = "sensitivity"
        const val KEY_GLOW = "glow"
        const val KEY_PARTICLES = "particles"
        const val KEY_SHOW_CHARACTER = "show_character"
        const val KEY_DANCE = "dance"
    }
}
