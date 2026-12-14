package net.banatech.app.android.otobana.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import net.banatech.app.android.otobana.settings.ColorPalette

/** パレットを色相シフト込みで事前計算し、毎フレームの色計算を配列参照だけにする */
class PaletteLut(palette: ColorPalette, hueShift: Float) {
    private val colors: Array<Color>

    init {
        val stops = palette.colors.map { shiftHue(Color(it), hueShift) }
        colors = Array(SIZE) { i ->
            val pos = i.toFloat() / SIZE * stops.size
            val index = pos.toInt()
            lerp(stops[index % stops.size], stops[(index + 1) % stops.size], pos - index)
        }
    }

    /** position は 0〜1 で一周する */
    fun colorAt(position: Float): Color {
        val wrapped = position - kotlin.math.floor(position)
        return colors[(wrapped * SIZE).toInt().coerceIn(0, SIZE - 1)]
    }

    private companion object {
        const val SIZE = 256

        fun shiftHue(color: Color, shift: Float): Color {
            if (shift == 0f) return color
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(color.toArgb(), hsv)
            hsv[0] = (hsv[0] + shift) % 360f
            return Color(android.graphics.Color.HSVToColor(hsv))
        }
    }
}

fun ColorPalette.previewColors(hueShift: Float): List<Color> {
    val lut = PaletteLut(this, hueShift)
    return List(colors.size + 1) { lut.colorAt(it.toFloat() / colors.size) }
}
