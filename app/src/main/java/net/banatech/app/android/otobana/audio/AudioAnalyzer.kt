package net.banatech.app.android.otobana.audio

import android.media.audiofx.Visualizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow

class AudioFrame(
    /** 低音から高音へ対数間隔で並べた各帯域の強さ（0〜1） */
    val bands: FloatArray,
    /** -1〜1に正規化した波形 */
    val waveform: FloatArray,
    val bass: Float,
    val energy: Float,
) {
    companion object {
        val EMPTY = AudioFrame(FloatArray(BAND_COUNT), FloatArray(0), 0f, 0f)
    }
}

const val BAND_COUNT = 64

sealed interface AnalyzerStatus {
    data object Stopped : AnalyzerStatus
    data object Running : AnalyzerStatus
    data class Error(val message: String) : AnalyzerStatus
}

class AudioAnalyzer {
    private var visualizer: Visualizer? = null

    private val _frame = MutableStateFlow(AudioFrame.EMPTY)
    val frame: StateFlow<AudioFrame> = _frame.asStateFlow()

    private val _status = MutableStateFlow<AnalyzerStatus>(AnalyzerStatus.Stopped)
    val status: StateFlow<AnalyzerStatus> = _status.asStateFlow()

    @Volatile
    private var latestWaveform = FloatArray(0)

    fun start() {
        if (visualizer != null) return
        try {
            // セッション0は端末全体の出力ミックスを表す。非推奨だが他アプリの音を取る唯一の手段
            val v = Visualizer(0)
            v.enabled = false
            v.captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(1024)
            // 音量に左右されずに解析できるよう正規化モードにする
            v.scalingMode = Visualizer.SCALING_MODE_NORMALIZED
            v.setDataCaptureListener(
                object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(v: Visualizer, waveform: ByteArray, samplingRate: Int) {
                        // 8bit符号なしPCM（128が無音）
                        latestWaveform = FloatArray(waveform.size) { ((waveform[it].toInt() and 0xFF) - 128) / 128f }
                    }

                    override fun onFftDataCapture(v: Visualizer, fft: ByteArray, samplingRate: Int) {
                        _frame.value = analyze(fft, samplingRate / 1000f, latestWaveform)
                    }
                },
                Visualizer.getMaxCaptureRate(),
                true,
                true,
            )
            v.enabled = true
            visualizer = v
            _status.value = AnalyzerStatus.Running
        } catch (e: RuntimeException) {
            _status.value = AnalyzerStatus.Error(e.message ?: e.javaClass.simpleName)
        }
    }

    fun stop() {
        visualizer?.let {
            it.enabled = false
            it.release()
        }
        visualizer = null
        _frame.value = AudioFrame.EMPTY
        if (_status.value == AnalyzerStatus.Running) _status.value = AnalyzerStatus.Stopped
    }

    private fun analyze(fft: ByteArray, samplingRateHz: Float, waveform: FloatArray): AudioFrame {
        // FFTの並びは [Re(0), Re(n/2), Re(1), Im(1), Re(2), Im(2), ...]
        val binCount = fft.size / 2
        val binHz = samplingRateHz / fft.size
        val magnitudes = FloatArray(binCount)
        for (k in 1 until binCount) {
            magnitudes[k] = hypot(fft[2 * k].toFloat(), fft[2 * k + 1].toFloat())
        }

        val bands = FloatArray(BAND_COUNT)
        for (b in 0 until BAND_COUNT) {
            val lowHz = bandEdgeHz(b)
            val highHz = bandEdgeHz(b + 1)
            val lowBin = (lowHz / binHz).toInt().coerceIn(1, binCount - 1)
            val highBin = (highHz / binHz).toInt().coerceIn(lowBin + 1, binCount)
            var peak = 0f
            for (k in lowBin until highBin) peak = maxOf(peak, magnitudes[k])
            val db = 20f * log10(peak + 1f)
            bands[b] = ((db - DB_FLOOR) / DB_RANGE).coerceIn(0f, 1f)
        }

        val bassBands = BAND_COUNT / 8
        val bass = bands.take(bassBands).average().toFloat()
        val energy = bands.average().toFloat()
        return AudioFrame(bands, waveform, bass, energy)
    }

    private fun bandEdgeHz(index: Int): Float =
        MIN_HZ * (MAX_HZ / MIN_HZ).pow(index.toFloat() / BAND_COUNT)

    private companion object {
        const val MIN_HZ = 40f
        const val MAX_HZ = 16000f
        const val DB_FLOOR = 8f
        const val DB_RANGE = 36f
    }
}
