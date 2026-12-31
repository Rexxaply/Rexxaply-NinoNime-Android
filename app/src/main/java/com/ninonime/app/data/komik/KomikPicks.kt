package com.ninonime.app.data.komik

import com.ninonime.app.data.GenreArt

/** Satu komik dengan peringkatnya di daftar populer sumbernya. */
class RankedComic(val rank: Int, val item: KomikItem)

/**
 * Pembagian daftar populer satu sumber untuk rak Beranda Ninokuu (murni, uji `KomikPicksTest`). Sepuluh teratas sudah tampil di Top 10, jadi "Paling banyak dibaca"
 * melanjutkannya dari peringkat 11 dan "Pilihan terbaik" diambil dari sisanya: tidak ada komik yang muncul di dua rak.
 */
object KomikPicks {
    const val TOP = 10
    const val MOST = 12

    fun most(pool: List<KomikItem>): List<RankedComic> = pool.drop(TOP).take(MOST).mapIndexed { i, c -> RankedComic(TOP + 1 + i, c) }.takeIf { it.size >= 3 }.orEmpty()

    /** Skor 0-10; sumber yang menilai dari 100 disamakan. 0 = tidak ada skornya. */
    fun score(c: KomikItem): Double = c.score.ifEmpty { c.rating }.replace(',', '.').toDoubleOrNull()?.let { if (it > 10) it / 10 else it }?.takeIf { it in 0.0..10.0 } ?: 0.0
    /** "8,9", atau kosong. */
    fun label(c: KomikItem): String = score(c).takeIf { it > 0 }?.let { String.format(java.util.Locale.US, "%.1f", it).replace('.', ',') }.orEmpty()

    /** Skor tertinggi di antara yang populer. Sumber tanpa skor (Komiku): yang populer dari genre yang berbeda-beda, supaya isinya beragam. */
    fun best(pool: List<KomikItem>, count: Int = 12): List<KomikItem> {
        val rest = pool.drop(TOP + MOST)
        if (rest.size < 4) return emptyList()
        val rated = rest.filter { score(it) > 0 }
        return if (rated.size >= 6) rated.sortedByDescending { score(it) }.take(count) else mixed(rest).take(count)
    }

    /** Bergiliran satu dari tiap genre utama; urutan populernya terjaga di dalam satu genre. */
    private fun mixed(items: List<KomikItem>): List<KomikItem> {
        val groups = items.groupBy { KomikFilters.shown(it.genres).firstOrNull().orEmpty() }.values
        return (0 until (groups.maxOfOrNull { it.size } ?: 0)).flatMap { i -> groups.mapNotNull { it.getOrNull(i) } }
    }

    /** Genre untuk satu hari, berganti tiap hari. [have] = genre milik sumbernya, [day] = nomor hari. */
    fun daily(have: List<String>, day: Long): String? = GenreArt.COMIC.filter { g -> GenreArt.find(have, g) { it } != null }.let { l -> if (l.isEmpty()) null else l[Math.floorMod(day, l.size.toLong()).toInt()] }
    /** Nomor hari menurut jam setempat. */
    fun today(now: Long, zone: java.util.TimeZone = java.util.TimeZone.getDefault()): Long = Math.floorDiv(now + zone.getOffset(now), 86_400_000L)
}
