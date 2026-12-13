package de.loporto.radiofire.playback

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Greift das dekodierte PCM-Signal ab (ohne Mikrofon-Berechtigung) und berechnet per FFT
 * logarithmisch verteilte Frequenzbänder. Die Werte werden um die Latenz des Audio-Puffers
 * verzögert ausgegeben, damit der Equalizer synchron zum Gehörten läuft.
 */
class SpectrumAnalyzer : TeeAudioProcessor.AudioBufferSink {
    companion object {
        const val BANDS = 40
        private const val N = 2048
        private const val HOP = 1024
        private const val LATENCY_MS = 280L
    }

    private var sampleRate = 44_100
    private var channels = 2
    private var encoding = C.ENCODING_PCM_16BIT

    private val window = FloatArray(N) { (0.5 * (1 - cos(2 * PI * it / (N - 1)))).toFloat() }
    private val ring = FloatArray(N)
    private var writePos = 0
    private var sinceLast = 0
    private val re = FloatArray(N)
    private val im = FloatArray(N)
    private val edges = IntArray(BANDS + 1)

    private val lock = Any()
    private val queue = ArrayDeque<Pair<Long, FloatArray>>()
    private var latest = FloatArray(BANDS)

    init {
        computeEdges()
    }

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        sampleRate = if (sampleRateHz > 0) sampleRateHz else 44_100
        channels = max(1, channelCount)
        this.encoding = encoding
        writePos = 0
        sinceLast = 0
        ring.fill(0f)
        computeEdges()
        synchronized(lock) { queue.clear() }
    }

    private fun computeEdges() {
        val fMin = 50.0
        val fMax = min(16_000.0, sampleRate / 2.0 - 1)
        for (i in 0..BANDS) {
            val f = fMin * (fMax / fMin).pow(i.toDouble() / BANDS)
            edges[i] = (f * N / sampleRate).roundToInt().coerceIn(1, N / 2 - 1)
        }
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        val bytesPerSample = when (encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_FLOAT -> 4
            else -> return
        }
        val b = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val frameBytes = bytesPerSample * channels
        while (b.remaining() >= frameBytes) {
            var sum = 0f
            for (c in 0 until channels) sum += if (bytesPerSample == 2) b.short / 32768f else b.float
            ring[writePos] = sum / channels
            writePos = (writePos + 1) % N
            if (++sinceLast >= HOP) {
                sinceLast = 0
                analyze()
            }
        }
    }

    private fun analyze() {
        for (i in 0 until N) {
            re[i] = ring[(writePos + i) % N] * window[i]
            im[i] = 0f
        }
        fft(re, im)
        val out = FloatArray(BANDS)
        for (band in 0 until BANDS) {
            val lo = edges[band]
            val hi = max(edges[band + 1], lo + 1)
            var peak = 0f
            for (k in lo until hi) {
                val m = re[k] * re[k] + im[k] * im[k]
                if (m > peak) peak = m
            }
            val mag = sqrt(peak) / (N / 4f)
            // leichte Anhebung der Höhen, damit das Bild ausgewogen wirkt
            val db = 20f * log10(max(mag, 1e-6f)) + 10f * band / BANDS
            out[band] = ((db + 60f) / 52f).coerceIn(0f, 1f)
        }
        val due = SystemClock.elapsedRealtime() + LATENCY_MS
        synchronized(lock) {
            queue.addLast(due to out)
            while (queue.size > 64) queue.removeFirst()
        }
    }

    /** Aktuelle Bandwerte 0..1, passend zum gerade hörbaren Audio. */
    fun current(): FloatArray {
        val now = SystemClock.elapsedRealtime()
        synchronized(lock) {
            while (queue.isNotEmpty() && queue.first().first <= now) latest = queue.removeFirst().second
            return latest
        }
    }

    fun reset() {
        synchronized(lock) {
            queue.clear()
            latest = FloatArray(BANDS)
        }
    }

    private fun fft(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2 * PI / len
            val wRe = cos(ang).toFloat()
            val wIm = sin(ang).toFloat()
            val half = len / 2
            var i = 0
            while (i < n) {
                var cRe = 1f
                var cIm = 0f
                for (k in 0 until half) {
                    val a = i + k
                    val b = a + half
                    val vRe = re[b] * cRe - im[b] * cIm
                    val vIm = re[b] * cIm + im[b] * cRe
                    re[b] = re[a] - vRe; im[b] = im[a] - vIm
                    re[a] += vRe; im[a] += vIm
                    val nRe = cRe * wRe - cIm * wIm
                    cIm = cRe * wIm + cIm * wRe
                    cRe = nRe
                }
                i += len
            }
            len = len shl 1
        }
    }
}
