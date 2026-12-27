package com.ninonime.app.data

import kotlin.math.sqrt

/**
 * Blur Gaussian untuk Android 11 ke bawah, yang belum punya blur dari sistemnya (murni, diuji di jvm-tests). Tiga kali rata-rata kotak
 * hasilnya hampir sama dengan Gaussian, dan lamanya tidak bergantung pada kuatnya blur. Resolusi gambarnya tetap, tidak dikecilkan dulu.
 */
object PixelBlur {
    /** [px] (ARGB, [w] x [h]) diburamkan di tempat. Tepinya diteruskan ke luar, jadi pinggir gambar tidak menggelap atau tembus. */
    fun blur(px: IntArray, w: Int, h: Int, sigma: Float) {
        require(px.size >= w * h)
        if (w <= 0 || h <= 0 || sigma < .5f) return
        val line = IntArray(maxOf(w, h))
        for (r in radii(sigma)) {
            if (r == 0) continue
            for (y in 0 until h) pass(px, y * w, 1, w, r, line)
            for (x in 0 until w) pass(px, x, w, h, r, line)
        }
    }

    /** Jari-jari tiga kotak yang bersama-sama paling dekat dengan Gaussian [sigma]. */
    internal fun radii(sigma: Float): IntArray {
        val low = sqrt(12f * sigma * sigma / 3 + 1).toInt().let { if (it % 2 == 0) it - 1 else it }
        val small = Math.round((12f * sigma * sigma - 3f * low * low - 12f * low - 9f) / (-4f * low - 4f))
        return IntArray(3) { ((if (it < small) low else low + 2) - 1) / 2 }
    }

    /** Rata-rata bergeser sepanjang satu baris atau kolom: [n] piksel mulai [at], berjarak [step]. */
    private fun pass(px: IntArray, at: Int, step: Int, n: Int, r: Int, line: IntArray) {
        for (i in 0 until n) line[i] = px[at + i * step]
        val first = line[0]; val last = line[n - 1]; val size = 2 * r + 1; val half = size / 2
        var a = (first ushr 24) * (r + 1); var red = (first shr 16 and 255) * (r + 1); var g = (first shr 8 and 255) * (r + 1); var b = (first and 255) * (r + 1)
        for (i in 1..r) { val p = if (i < n) line[i] else last; a += p ushr 24; red += p shr 16 and 255; g += p shr 8 and 255; b += p and 255 }
        for (i in 0 until n) {
            px[at + i * step] = ((a + half) / size shl 24) or ((red + half) / size shl 16) or ((g + half) / size shl 8) or ((b + half) / size)
            val inn = if (i + r + 1 < n) line[i + r + 1] else last; val out = if (i - r >= 0) line[i - r] else first
            a += (inn ushr 24) - (out ushr 24); red += (inn shr 16 and 255) - (out shr 16 and 255); g += (inn shr 8 and 255) - (out shr 8 and 255); b += (inn and 255) - (out and 255)
        }
    }
}
