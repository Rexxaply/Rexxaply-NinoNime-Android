package com.ninonime.app.data.komik

/** Matematika murni fitur "Bagikan halaman" (tanpa Android, diuji di jvm-tests). */
object ShareMath {
    /** Halaman yang ikut di pratinjau: satu di atas, halaman di layar, satu di bawah (terpotong di ujung chapter). Nomor 1-based. */
    fun pageWindow(page: Int, total: Int): IntRange {
        if (total <= 0) return 1..0
        val p = page.coerceIn(1, total)
        return (p - 1).coerceAtLeast(1)..(p + 1).coerceAtMost(total)
    }

    /** Lebar tumpukan: sama untuk semua halaman, tidak lebih dari [maxW], dan tinggi total tidak lebih dari [maxH] (hemat memori). */
    fun stackWidth(widths: List<Int>, heights: List<Int>, maxW: Int = 1080, maxH: Int = 12000): Int {
        if (widths.isEmpty()) return 1
        val w0 = minOf(maxW, widths.max()).coerceAtLeast(1)
        val h0 = scaledHeights(widths, heights, w0).sum().coerceAtLeast(1)
        return if (h0 > maxH) (w0.toLong() * maxH / h0).toInt().coerceAtLeast(1) else w0
    }

    /** Tinggi tiap halaman setelah diskalakan ke lebar [w] (proporsi tetap). */
    fun scaledHeights(widths: List<Int>, heights: List<Int>, w: Int): List<Int> =
        widths.indices.map { i -> (heights[i].toLong() * w / widths[i].coerceAtLeast(1)).toInt().coerceAtLeast(1) }

    /** Rentang y [atas, bawah) tiap halaman di dalam tumpukan. */
    fun spans(heights: List<Int>): List<Pair<Int, Int>> {
        var y = 0
        return heights.map { h -> (y to y + h).also { y += h } }
    }

    /** Geser/ubah ukuran satu sumbu: batas dijepit ke 0..[max] dan ukuran minimal [min]. Mengembalikan (awal, akhir). */
    fun clampSpan(a: Float, b: Float, max: Float, min: Float): Pair<Float, Float> {
        var s = a.coerceIn(0f, max); var e = b.coerceIn(0f, max)
        if (e - s < min) { if (s + min <= max) e = s + min else { e = max; s = max - min } }
        return s to e
    }

    /** Pindahkan rentang [start]..[end] sejauh [delta] di dalam 0..[max] dengan mempertahankan ukurannya tetap utuh. */
    fun moveSpan(start: Float, end: Float, delta: Float, max: Float): Pair<Float, Float> {
        val m = max.coerceAtLeast(0f)
        val span = (end - start).coerceIn(0f, m)
        val s = (start + delta).coerceIn(0f, (m - span).coerceAtLeast(0f))
        return s to (s + span)
    }
}
