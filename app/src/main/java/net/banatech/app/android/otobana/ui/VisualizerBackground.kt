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
import androidx.compose.ui.graphics.lerp
import net.banatech.app.android.otobana.audio.AudioFrame
import net.banatech.app.android.otobana.audio.BAND_COUNT
import net.banatech.app.android.otobana.settings.VisualizerSettings
import net.banatech.app.android.otobana.settings.VisualizerStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val PARTICLE_COUNT = 160
private const val KICK_RING_COUNT = 12
private const val TWO_PI = (2 * PI).toFloat()

/** フレームごとに更新する描画用の状態。再コンポーズを避けるため配列を直接書き換える */
private class VisualizerState {
    val levels = FloatArray(BAND_COUNT)
    var bass = 0f
    var energy = 0f
    var timeSec = 0f
    var colorPhase = 0f
    val waveform = FloatArray(WAVE_POINTS)

    val px = FloatArray(PARTICLE_COUNT)
    val py = FloatArray(PARTICLE_COUNT)
    val vx = FloatArray(PARTICLE_COUNT)
    val vy = FloatArray(PARTICLE_COUNT)
    val life = FloatArray(PARTICLE_COUNT)
    val particleColor = FloatArray(PARTICLE_COUNT)
    private var nextParticle = 0

    val ringRadius = FloatArray(KICK_RING_COUNT)
    val ringLife = FloatArray(KICK_RING_COUNT)
    val ringColor = FloatArray(KICK_RING_COUNT)
    private var nextRing = 0

    private var previousBass = 0f

    fun update(frame: AudioFrame, settings: VisualizerSettings, dt: Float) {
        timeSec += dt
        val gain = settings.sensitivity
        for (i in 0 until BAND_COUNT) {
            val target = (frame.bands.getOrElse(i) { 0f } * gain).coerceAtMost(1f)
            // 立ち上がりは速く、減衰はゆっくりにして跳ねる動きにする
            val rate = if (target > levels[i]) 0.6f else 0.12f
            levels[i] += (target - levels[i]) * rate
        }
        val targetBass = (frame.bass * gain).coerceAtMost(1f)
        bass += (targetBass - bass) * if (targetBass > bass) 0.5f else 0.1f
        energy += ((frame.energy * gain).coerceAtMost(1f) - energy) * 0.1f
        colorPhase += dt * settings.colorCycleSpeed * (0.02f + energy * 0.12f)

        val wave = frame.waveform
        for (i in 0 until WAVE_POINTS) {
            val target = if (wave.isEmpty()) 0f else wave[i * wave.size / WAVE_POINTS] * gain
            waveform[i] += (target - waveform[i]) * 0.5f
        }

        val kick = targetBass - previousBass
        previousBass = targetBass
        if (kick > 0.08f) {
            if (settings.particles) emitParticles((kick * 120).toInt().coerceAtMost(24))
            emitRing(kick)
        }

        for (i in 0 until PARTICLE_COUNT) {
            if (life[i] <= 0f) continue
            px[i] += vx[i] * dt
            py[i] += vy[i] * dt
            vx[i] *= 0.985f
            vy[i] *= 0.985f
            life[i] -= dt * 0.6f
        }
        for (i in 0 until KICK_RING_COUNT) {
            if (ringLife[i] <= 0f) continue
            ringRadius[i] += dt * 0.45f
            ringLife[i] -= dt * 0.7f
        }
    }

    private fun emitParticles(count: Int) {
        repeat(count) {
            val i = nextParticle
            nextParticle = (nextParticle + 1) % PARTICLE_COUNT
            val angle = Random.nextFloat() * TWO_PI
            val speed = 0.15f + Random.nextFloat() * 0.35f
            px[i] = cos(angle) * 0.2f
            py[i] = sin(angle) * 0.2f
            vx[i] = cos(angle) * speed
            vy[i] = sin(angle) * speed
            life[i] = 1f
            particleColor[i] = colorPhase + Random.nextFloat() * 0.3f
        }
    }

    private fun emitRing(kick: Float) {
        val i = nextRing
        nextRing = (nextRing + 1) % KICK_RING_COUNT
        ringRadius[i] = 0.1f
        ringLife[i] = (0.5f + kick * 3f).coerceAtMost(1f)
        ringColor[i] = colorPhase + Random.nextFloat() * 0.2f
    }

    companion object {
        const val WAVE_POINTS = 128
    }
}

@Composable
fun VisualizerBackground(frame: AudioFrame, settings: VisualizerSettings, modifier: Modifier = Modifier) {
    val latestFrame by rememberUpdatedState(frame)
    val latestSettings by rememberUpdatedState(settings)
    val state = remember { VisualizerState() }
    val lut = remember(settings.palette, settings.hueShift) { PaletteLut(settings.palette, settings.hueShift) }
    var frameTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
                state.update(latestFrame, latestSettings, dt)
                frameTick = now
            }
        }
    }

    Canvas(modifier) {
        // frameTickを読むことで毎フレーム再描画させる
        frameTick
        val ctx = DrawContext(state, lut, settings)
        drawBackdrop(ctx)
        if (settings.particles) drawParticles(ctx)
        when (settings.style) {
            VisualizerStyle.RADIAL -> drawRadial(ctx)
            VisualizerStyle.SPECTRUM -> drawSpectrum(ctx)
            VisualizerStyle.WAVE -> drawWave(ctx)
            VisualizerStyle.RINGS -> drawRings(ctx)
        }
    }
}

private class DrawContext(val s: VisualizerState, val lut: PaletteLut, val settings: VisualizerSettings) {
    fun color(position: Float) = lut.colorAt(s.colorPhase + position)
    val glow get() = settings.glow
}

private fun DrawScope.focus() = Offset(size.width / 2f, size.height * 0.4f)
private fun DrawScope.unit() = min(size.width, size.height)

private fun DrawScope.drawBackdrop(c: DrawContext) {
    val base = c.color(0f)
    drawRect(
        Brush.radialGradient(
            colors = listOf(
                lerp(Color.Black, base, 0.12f + c.s.bass * 0.25f),
                lerp(Color.Black, c.color(0.3f), 0.05f),
                Color.Black,
            ),
            center = focus(),
            radius = maxOf(size.width, size.height) * 0.8f,
        ),
    )
}

/** にじみ用の太線と芯の細線を重ねて光って見せる */
private fun DrawScope.glowLine(c: DrawContext, color: Color, start: Offset, end: Offset, width: Float) {
    if (c.glow > 0f) {
        drawLine(color.copy(alpha = 0.3f * c.glow), start, end, strokeWidth = width * 3f, cap = StrokeCap.Round, blendMode = BlendMode.Plus)
    }
    drawLine(color, start, end, strokeWidth = width, cap = StrokeCap.Round)
}

private fun DrawScope.glowPath(c: DrawContext, path: Path, color: Color, width: Float) {
    if (c.glow > 0f) {
        drawPath(path, color.copy(alpha = 0.4f * c.glow), style = Stroke(width = width * 4f), blendMode = BlendMode.Plus)
    }
    drawPath(path, color, style = Stroke(width = width))
}

private fun DrawScope.drawParticles(c: DrawContext) {
    val s = c.s
    val center = focus()
    val unit = unit()
    for (i in 0 until PARTICLE_COUNT) {
        val life = s.life[i]
        if (life <= 0f) continue
        val p = center + Offset(s.px[i], s.py[i]) * unit
        val color = c.lut.colorAt(s.particleColor[i])
        if (c.glow > 0f) {
            drawCircle(color.copy(alpha = life * 0.4f * c.glow), radius = unit * 0.012f, center = p, blendMode = BlendMode.Plus)
        }
        drawCircle(color.copy(alpha = life), radius = unit * 0.004f, center = p)
    }
}

private fun DrawScope.drawRadial(c: DrawContext) {
    val s = c.s
    val center = focus()
    val unit = unit()
    val rotation = s.timeSec * 0.15f
    val baseRadius = unit * (0.17f + s.bass * 0.03f)
    val maxBar = unit * 0.26f
    val barCount = BAND_COUNT * 2
    val barWidth = (TWO_PI * baseRadius / barCount) * 0.55f
    for (i in 0 until barCount) {
        // 左右対称にするため、両側で同じ帯域を使う
        val band = if (i < BAND_COUNT) i else barCount - 1 - i
        val angle = rotation + i.toFloat() / barCount * TWO_PI - PI.toFloat() / 2f
        val dir = Offset(cos(angle), sin(angle))
        val start = center + dir * baseRadius
        val end = center + dir * (baseRadius + 4f + s.levels[band] * maxBar)
        glowLine(c, c.color(band.toFloat() / BAND_COUNT * 0.5f), start, end, barWidth)
    }

    val wavePath = Path()
    val waveRadius = baseRadius * 0.82f
    for (i in 0..VisualizerState.WAVE_POINTS) {
        val idx = i % VisualizerState.WAVE_POINTS
        val angle = -rotation * 1.5f + idx.toFloat() / VisualizerState.WAVE_POINTS * TWO_PI
        val p = center + Offset(cos(angle), sin(angle)) * (waveRadius * (1f + s.waveform[idx] * 0.35f))
        if (i == 0) wavePath.moveTo(p.x, p.y) else wavePath.lineTo(p.x, p.y)
    }
    glowPath(c, wavePath, c.color(0.5f), unit * 0.005f)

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

private fun DrawScope.drawSpectrum(c: DrawContext) {
    val s = c.s
    val baseline = size.height * 0.55f
    val perSide = BAND_COUNT / 2
    val slot = size.width / (perSide * 2)
    val barWidth = slot * 0.6f
    val maxHeight = size.height * 0.32f
    for (i in 0 until perSide) {
        // 中央が低音、外側ほど高音になるよう左右対称に並べる
        val level = maxOf(s.levels[i * 2], s.levels[i * 2 + 1])
        val height = 4f + level * maxHeight
        val color = c.color(i.toFloat() / perSide * 0.5f)
        for (side in listOf(-1, 1)) {
            val x = size.width / 2f + side * (i + 0.5f) * slot
            glowLine(c, color, Offset(x, baseline), Offset(x, baseline - height), barWidth)
            drawLine(color.copy(alpha = 0.2f), Offset(x, baseline + barWidth), Offset(x, baseline + barWidth + height * 0.35f), strokeWidth = barWidth, cap = StrokeCap.Round)
        }
    }
    drawLine(c.color(0f).copy(alpha = 0.5f), Offset(0f, baseline + barWidth * 0.5f), Offset(size.width, baseline + barWidth * 0.5f), strokeWidth = 2f)
}

private fun DrawScope.drawWave(c: DrawContext) {
    val s = c.s
    val midY = size.height * 0.42f
    val amplitude = size.height * 0.22f

    // 周波数帯域を滑らかな山として上下対称に塗る
    val mountain = Path()
    mountain.moveTo(0f, midY)
    for (i in 0 until BAND_COUNT) {
        val x = size.width * i / (BAND_COUNT - 1)
        mountain.lineTo(x, midY - s.levels[i] * amplitude)
    }
    for (i in BAND_COUNT - 1 downTo 0) {
        val x = size.width * i / (BAND_COUNT - 1)
        mountain.lineTo(x, midY + s.levels[i] * amplitude)
    }
    mountain.close()
    drawPath(
        mountain,
        Brush.horizontalGradient(listOf(c.color(0f), c.color(0.25f), c.color(0.5f)).map { it.copy(alpha = 0.35f) }),
    )

    // 位相をずらした波形を3本重ねる
    for (layer in 0 until 3) {
        val path = Path()
        val scale = 1f - layer * 0.25f
        val offset = layer * VisualizerState.WAVE_POINTS / 6
        for (i in 0 until VisualizerState.WAVE_POINTS) {
            val x = size.width * i / (VisualizerState.WAVE_POINTS - 1)
            val sample = s.waveform[(i + offset) % VisualizerState.WAVE_POINTS]
            val y = midY + sample * amplitude * 1.2f * scale + sin(s.timeSec * 1.5f + i * 0.08f + layer) * 6f
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        glowPath(c, path, c.color(0.15f + layer * 0.2f).copy(alpha = 1f - layer * 0.25f), unit() * 0.004f)
    }
}

private fun DrawScope.drawRings(c: DrawContext) {
    val s = c.s
    val center = focus()
    val unit = unit()

    for (i in 0 until KICK_RING_COUNT) {
        val life = s.ringLife[i]
        if (life <= 0f) continue
        val color = c.lut.colorAt(s.ringColor[i]).copy(alpha = life)
        val radius = s.ringRadius[i] * unit
        if (c.glow > 0f) {
            drawCircle(color.copy(alpha = life * 0.3f * c.glow), radius, center, style = Stroke(unit * 0.03f), blendMode = BlendMode.Plus)
        }
        drawCircle(color, radius, center, style = Stroke(unit * 0.006f))
    }

    val ringCount = 8
    val bandsPerRing = BAND_COUNT / ringCount
    for (r in 0 until ringCount) {
        var level = 0f
        for (b in 0 until bandsPerRing) level += s.levels[r * bandsPerRing + b]
        level /= bandsPerRing
        val radius = unit * (0.05f + r * 0.04f) + level * unit * 0.035f
        val color = c.color(r.toFloat() / ringCount * 0.6f)
        // 各リングを途切れた弧にして、交互に逆回転させる
        val direction = if (r % 2 == 0) 1f else -1f
        val startAngle = (s.timeSec * (20f + r * 6f) * direction) % 360f
        val sweep = 120f + level * 200f
        val topLeft = center - Offset(radius, radius)
        val arcSize = androidx.compose.ui.geometry.Size(radius * 2, radius * 2)
        val stroke = unit * (0.004f + level * 0.012f)
        for (k in 0 until 2) {
            val angle = startAngle + k * 180f
            if (c.glow > 0f) {
                drawArc(color.copy(alpha = 0.3f * c.glow), angle, sweep * 0.5f, false, topLeft, arcSize, style = Stroke(stroke * 3f, cap = StrokeCap.Round), blendMode = BlendMode.Plus)
            }
            drawArc(color.copy(alpha = 0.5f + level * 0.5f), angle, sweep * 0.5f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
    }

    drawCircle(
        Brush.radialGradient(listOf(c.color(0f).copy(alpha = 0.2f + s.bass * 0.6f), Color.Transparent), center = center, radius = unit * 0.06f),
        radius = unit * 0.06f,
        center = center,
    )
}
