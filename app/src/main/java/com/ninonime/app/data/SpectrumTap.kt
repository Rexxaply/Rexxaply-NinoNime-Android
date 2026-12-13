package com.ninonime.app.data

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Penyadap spektrum lagu yang sedang diputar ExoPlayer (tanpa izin mikrofon): ikut membaca PCM 16-bit di jalur audio, lalu FFT 1024 titik
 * dibagi [BANDS] pita berskala log. [bands] bernilai 0..1 (diperbarui ±35×/detik); [lastAt] = waktu pembaruan terakhir (nanoTime) untuk
 * mengetahui apakah data nyata masih mengalir.
 */
@UnstableApi
class SpectrumTap {
    companion object {
        const val BANDS = 28; private const val N = 1024
        /** Selang antara PCM dibaca di jalur audio dan benar-benar terdengar (buffer AudioTrack + keluaran perangkat); diukur dari rekaman layar ±440 ms. */
        const val LAG_NS = 430_000_000L
        private const val KEEP = 64
    }

    private val lock = Any()
    private val hist = Array(KEEP) { FloatArray(BANDS) }
    private val histAt = LongArray(KEEP)
    private var histN = 0

    /** Spektrum yang sedang terdengar saat [nowNs]: entri terbaru yang umurnya ≥ [LAG_NS]. Null bila belum ada (masih mengisi jeda). */
    fun bandsAt(nowNs: Long): FloatArray? = synchronized(lock) {
        val cut = nowNs - LAG_NS
        var best = -1
        for (k in 0 until minOf(histN, KEEP)) if (histAt[k] in 1..cut && (best < 0 || histAt[k] > histAt[best])) best = k
        if (best < 0) null else hist[best]
    }

    @Volatile var bands: FloatArray = FloatArray(BANDS)
        private set
    @Volatile var lastAt: Long = 0L
        private set

    private var rate = 44100
    private var ch = 2
    private var pcm16 = true
    private val ring = FloatArray(N)
    private var fill = 0
    private var lastRun = 0L
    private val re = FloatArray(N)
    private val im = FloatArray(N)
    private val win = FloatArray(N) { (0.5 - 0.5 * cos(2 * PI * it / (N - 1))).toFloat() }
    private val cosT = FloatArray(N / 2) { cos(2 * PI * it / N).toFloat() }
    private val sinT = FloatArray(N / 2) { -sin(2 * PI * it / N).toFloat() }

    val sink = object : TeeAudioProcessor.AudioBufferSink {
        override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
            synchronized(lock) { histN = 0; for (k in 0 until KEEP) histAt[k] = 0L }
            rate = sampleRateHz.coerceAtLeast(8000); ch = channelCount.coerceAtLeast(1); pcm16 = encoding == C.ENCODING_PCM_16BIT
            fill = 0
        }

        override fun handleBuffer(buffer: ByteBuffer) {
            if (!pcm16) return
            val b = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            val frames = b.remaining() / (2 * ch)
            if (frames <= 0) return
            // mono rata-rata dimasukkan ke cincin 1024 sampel terakhir
            for (f in 0 until frames) {
                var s = 0f
                for (c in 0 until ch) s += b.short.toFloat()
                push(s / ch / 32768f)
            }
            val now = System.nanoTime()
            if (fill >= N && now - lastRun > 28_000_000L) { lastRun = now; analyse(now) }
        }
    }

    private var pos = 0
    private fun push(v: Float) { ring[pos] = v; pos = (pos + 1) % N; if (fill < N) fill++ }

    private fun analyse(now: Long) {
        for (i in 0 until N) { re[i] = ring[(pos + i) % N] * win[i]; im[i] = 0f }
        fft()
        val out = bandsFromFft()
        bands = out; lastAt = now
        synchronized(lock) { val k = histN % KEEP; out.copyInto(hist[k]); histAt[k] = now; histN++ }
    }

    /** Spektrum dari 1024 sampel mono yang berakhir di indeks [end] (untuk membuat video bagikan profil; tidak menyentuh data pemutar). */
    fun offline(mono: FloatArray, end: Int, sampleRate: Int): FloatArray {
        rate = sampleRate.coerceAtLeast(8000)
        for (i in 0 until N) { val k = end - N + i; re[i] = (if (k in mono.indices) mono[k] else 0f) * win[i]; im[i] = 0f }
        fft()
        return bandsFromFft()
    }

    private fun bandsFromFft(): FloatArray {
        val out = FloatArray(BANDS)
        val binHz = rate.toFloat() / N
        val fMin = 50f; val fMax = minOf(14000f, rate / 2f * 0.92f)
        val ratio = Math.pow((fMax / fMin).toDouble(), 1.0 / BANDS).toFloat()
        var f0 = fMin
        for (i in 0 until BANDS) {
            val f1 = f0 * ratio
            val k0 = (f0 / binHz).toInt().coerceIn(1, N / 2 - 1)
            val k1 = (f1 / binHz).toInt().coerceIn(k0, N / 2 - 1)
            var mx = 0f
            for (k in k0..k1) { val m = sqrt(re[k] * re[k] + im[k] * im[k]); if (m > mx) mx = m }
            val amp = mx / (N / 4f)                                   // ≈ bagian dari skala penuh
            val db = 20f * log10(amp + 1e-6f)
            // jendela 52 dB (lebih rapat = lonjakan lebih tegas) dan bass diangkat (+≈10 dB di pita terendah) agar dentuman terlihat jelas; treble sedikit diangkat
            out[i] = ((db + 66f + i * 0.4f + maxOf(0, 7 - i) * 1.4f) / 52f).coerceIn(0f, 1f)
            f0 = f1
        }
        return out
    }

    private fun fft() {
        // pembalikan bit
        var j = 0
        for (i in 1 until N) {
            var bit = N shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) { val tr = re[i]; re[i] = re[j]; re[j] = tr; val ti = im[i]; im[i] = im[j]; im[j] = ti }
        }
        var len = 2
        while (len <= N) {
            val half = len / 2; val step = N / len
            var i = 0
            while (i < N) {
                for (k in 0 until half) {
                    val wr = cosT[k * step]; val wi = sinT[k * step]
                    val a = i + k; val b = a + half
                    val xr = re[b] * wr - im[b] * wi; val xi = re[b] * wi + im[b] * wr
                    re[b] = re[a] - xr; im[b] = im[a] - xi; re[a] += xr; im[a] += xi
                }
                i += len
            }
            len = len shl 1
        }
    }
}
