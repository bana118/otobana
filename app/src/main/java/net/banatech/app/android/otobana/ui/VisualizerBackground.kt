package net.banatech.app.android.otobana.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import net.banatech.app.android.otobana.audio.AudioFrame
import net.banatech.app.android.otobana.audio.BAND_COUNT
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val PARTICLE_COUNT = 160

/** フレームごとに更新する描画用の状態。再コンポーズを避けるため配列を直接書き換える */
private class VisualizerState {
    val levels = FloatArray(BAND_COUNT)
    var bass = 0f
    var energy = 0f
    var timeSec = 0f
    var hue = 200f
    val waveform = FloatArray(WAVE_POINTS)

    val px = FloatArray(PARTICLE_COUNT)
    val py = FloatArray(PARTICLE_COUNT)
    val vx = FloatArray(PARTICLE_COUNT)
    val vy = FloatArray(PARTICLE_COUNT)
    val life = FloatArray(PARTICLE_COUNT)
    val particleHue = FloatArray(PARTICLE_COUNT)
    private var nextParticle = 0
    private var previousBass = 0f

    fun update(frame: AudioFrame, dt: Float) {
        timeSec += dt
        for (i in 0 until BAND_COUNT) {
            val target = frame.bands.getOrElse(i) { 0f }
            // 立ち上がりは速く、減衰はゆっくりにして跳ねる動きにする
            val rate = if (target > levels[i]) 0.6f else 0.12f
            levels[i] += (target - levels[i]) * rate
        }
        bass += (frame.bass - bass) * if (frame.bass > bass) 0.5f else 0.1f
        energy += (frame.energy - energy) * 0.1f
        hue = (hue + dt * (6f + energy * 40f)) % 360f

        val wave = frame.waveform
        for (i in 0 until WAVE_POINTS) {
            val target = if (wave.isEmpty()) 0f else wave[i * wave.size / WAVE_POINTS]
            waveform[i] += (target - waveform[i]) * 0.5f
        }

        val kick = frame.bass - previousBass
        previousBass = frame.bass
        if (kick > 0.08f) emitParticles((kick * 120).toInt().coerceAtMost(24))

        for (i in 0 until PARTICLE_COUNT) {
            if (life[i] <= 0f) continue
            px[i] += vx[i] * dt
            py[i] += vy[i] * dt
            vx[i] *= 0.985f
            vy[i] *= 0.985f
            life[i] -= dt * 0.6f
        }
    }

    private fun emitParticles(count: Int) {
        repeat(count) {
            val i = nextParticle
            nextParticle = (nextParticle + 1) % PARTICLE_COUNT
            val angle = Random.nextFloat() * 2f * PI.toFloat()
            val speed = 0.15f + Random.nextFloat() * 0.35f
            px[i] = cos(angle) * 0.2f
            py[i] = sin(angle) * 0.2f
            vx[i] = cos(angle) * speed
            vy[i] = sin(angle) * speed
            life[i] = 1f
            particleHue[i] = (hue + Random.nextFloat() * 80f) % 360f
        }
    }

    companion object {
        const val WAVE_POINTS = 128
    }
}

@Composable
fun VisualizerBackground(frame: AudioFrame, modifier: Modifier = Modifier) {
    val latestFrame by rememberUpdatedState(frame)
    val state = remember { VisualizerState() }
    var frameTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
                state.update(latestFrame, dt)
                frameTick = now
            }
        }
    }

    Canvas(modifier) {
        // frameTickを読むことで毎フレーム再描画させる
        frameTick
        drawVisualizer(state)
    }
}

private fun DrawScope.drawVisualizer(s: VisualizerState) {
    val center = Offset(size.width / 2f, size.height * 0.4f)
    val unit = min(size.width, size.height)

    drawRect(
        Brush.radialGradient(
            colors = listOf(
                Color.hsv(s.hue, 0.7f, 0.12f + s.bass * 0.25f),
                Color.hsv((s.hue + 60f) % 360f, 0.8f, 0.04f),
                Color.Black,
            ),
            center = center,
            radius = maxOf(size.width, size.height) * 0.8f,
        ),
    )

    drawParticles(s, center, unit)

    val rotation = s.timeSec * 0.15f
    val baseRadius = unit * (0.17f + s.bass * 0.03f)
    val maxBar = unit * 0.26f
    val barCount = BAND_COUNT * 2
    val barWidth = (2f * PI.toFloat() * baseRadius / barCount) * 0.55f
    for (i in 0 until barCount) {
        // 左右対称にするため、上下で同じ帯域を使う
        val band = if (i < BAND_COUNT) i else barCount - 1 - i
        val level = s.levels[band]
        val angle = rotation + i.toFloat() / barCount * 2f * PI.toFloat() - PI.toFloat() / 2f
        val dir = Offset(cos(angle), sin(angle))
        val start = center + dir * baseRadius
        val end = center + dir * (baseRadius + 4f + level * maxBar)
        val color = Color.hsv((s.hue + band * 2.5f) % 360f, 0.75f, 1f)
        drawLine(color.copy(alpha = 0.18f), start, end, strokeWidth = barWidth * 3f, cap = StrokeCap.Round, blendMode = BlendMode.Plus)
        drawLine(color, start, end, strokeWidth = barWidth, cap = StrokeCap.Round)
    }

    val wavePath = Path()
    val waveRadius = baseRadius * 0.82f
    for (i in 0..VisualizerState.WAVE_POINTS) {
        val idx = i % VisualizerState.WAVE_POINTS
        val angle = -rotation * 1.5f + idx.toFloat() / VisualizerState.WAVE_POINTS * 2f * PI.toFloat()
        val r = waveRadius * (1f + s.waveform[idx] * 0.35f)
        val p = center + Offset(cos(angle), sin(angle)) * r
        if (i == 0) wavePath.moveTo(p.x, p.y) else wavePath.lineTo(p.x, p.y)
    }
    val waveColor = Color.hsv((s.hue + 180f) % 360f, 0.5f, 1f)
    drawPath(wavePath, waveColor.copy(alpha = 0.25f), style = Stroke(width = unit * 0.02f), blendMode = BlendMode.Plus)
    drawPath(wavePath, waveColor, style = Stroke(width = unit * 0.005f))

    drawCircle(
        Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.10f + s.bass * 0.35f), Color.Transparent),
            center = center,
            radius = waveRadius,
        ),
        radius = waveRadius,
        center = center,
    )
}

private fun DrawScope.drawParticles(s: VisualizerState, center: Offset, unit: Float) {
    for (i in 0 until PARTICLE_COUNT) {
        val life = s.life[i]
        if (life <= 0f) continue
        val p = center + Offset(s.px[i], s.py[i]) * unit
        val color = Color.hsv(s.particleHue[i], 0.6f, 1f)
        drawCircle(color.copy(alpha = life * 0.25f), radius = unit * 0.012f, center = p, blendMode = BlendMode.Plus)
        drawCircle(color.copy(alpha = life), radius = unit * 0.004f, center = p)
    }
}
