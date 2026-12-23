package com.ninonime.app.data

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/** Spektrum lagu untuk equalizer Musik Profil: FFT [N] titik dibagi [BANDS] pita berskala log bernilai 0..1. Murni, dipakai HP dan PC. */
class Spectrum(var rate: Int = 44100) {
    companion object { const val BANDS = 28; const val N = 1024 }

    private val re = FloatArray(N)
    private val im = FloatArray(N)
    private val win = FloatArray(N) { (0.5 - 0.5 * cos(2 * PI * it / (N - 1))).toFloat() }
    private val cosT = FloatArray(N / 2) { cos(2 * PI * it / N).toFloat() }
    private val sinT = FloatArray(N / 2) { -sin(2 * PI * it / N).toFloat() }

    /** [sample] memberi [N] sampel terakhir (-1..1), dari yang paling lama. */
    fun of(sample: (Int) -> Float): FloatArray {
        for (i in 0 until N) { re[i] = sample(i) * win[i]; im[i] = 0f }
        fft()
        return bands()
    }

    private fun bands(): FloatArray {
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
