package com.ninonime.app.data.komik

/**
 * Susunan halaman mode Slide di tablet miring: halaman 1 (sampul) sendirian, sesudahnya dua-dua seperti buku terbuka. Murni (dites di jvm-tests).
 * Nomor halaman mulai dari 1; urutan kiri-kanannya ditentukan layar menurut arah baca.
 */
object PageSpread {
    /** [alone] = halaman mendatar yang sudah memuat dua halaman sekaligus, jadi tidak dipasangkan. */
    fun build(total: Int, two: Boolean, alone: Set<Int> = emptySet()): List<IntRange> {
        if (!two) return (1..total).map { it..it }
        val out = ArrayList<IntRange>(total / 2 + 1)
        var p = 1
        while (p <= total) {
            val pair = p > 1 && p < total && p !in alone && p + 1 !in alone
            out += if (pair) p..p + 1 else p..p
            p = out.last().last + 1
        }
        return out
    }

    /** Urutan bentangan yang memuat halaman [page]; di luar jangkauan = yang terdekat. */
    fun at(spreads: List<IntRange>, page: Int): Int = spreads.indexOfFirst { page <= it.last }.let { if (it < 0) spreads.lastIndex.coerceAtLeast(0) else it }

    /** "4" atau "4-5" untuk penghitung halaman. */
    fun label(r: IntRange): String = if (r.first == r.last) "${r.first}" else "${r.first}-${r.last}"
}
