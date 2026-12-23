package com.ninonime.app.data

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Penyadap spektrum lagu yang sedang diputar ExoPlayer (tanpa izin mikrofon): ikut membaca PCM 16-bit di jalur audio, lalu
 * dihitung [Spectrum]. [bands] bernilai 0..1 (diperbarui ±35×/detik); [lastAt] = waktu pembaruan terakhir (nanoTime) untuk
 * mengetahui apakah data nyata masih mengalir.
 */
@UnstableApi
class SpectrumTap {
    companion object {
        const val BANDS = Spectrum.BANDS; private const val N = Spectrum.N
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

    private val spectrum = Spectrum()
    private var ch = 2
    private var pcm16 = true
    private val ring = FloatArray(N)
    private var fill = 0
    private var lastRun = 0L

    val sink = object : TeeAudioProcessor.AudioBufferSink {
        override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
            synchronized(lock) { histN = 0; for (k in 0 until KEEP) histAt[k] = 0L }
            spectrum.rate = sampleRateHz.coerceAtLeast(8000); ch = channelCount.coerceAtLeast(1); pcm16 = encoding == C.ENCODING_PCM_16BIT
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
        val out = spectrum.of { ring[(pos + it) % N] }
        bands = out; lastAt = now
        synchronized(lock) { val k = histN % KEEP; out.copyInto(hist[k]); histAt[k] = now; histN++ }
    }
}
