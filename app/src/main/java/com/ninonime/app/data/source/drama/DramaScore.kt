package com.ninonime.app.data.source.drama

import java.util.Locale

/**
 * Aturan murni (tanpa API Android, diuji di JVM) untuk rak "Top Drama" Jepang/Korea: membuang konten animasi dan
 * menjaga skor tetap masuk akal. Judul dengan sedikit suara sering berskor 10,0 dan menang di urutan "rating" sumber.
 */
object DramaScore {
    /** Jumlah suara minimal agar skor dipercaya bila sumber memberi jumlah suara. */
    const val MIN_VOTES = 50

    private val ANIME_WORDS = listOf("animation", "anime", "animasi")

    /** true untuk nama genre/tag animasi ("Animation", "Anime", "Animasi", "category-animation" dst.). */
    fun isAnimeGenre(genre: String): Boolean {
        val g = genre.trim().lowercase(Locale.ROOT)
        return g.isNotEmpty() && ANIME_WORDS.any { g == it || g.contains(it) }
    }

    fun hasAnimeGenre(genres: Iterable<String>): Boolean = genres.any { isAnimeGenre(it) }

    /**
     * Skor yang boleh ditampilkan/diurutkan. null bila tidak ada, nol, atau tidak meyakinkan:
     *  - jumlah suara diketahui dan di bawah [MIN_VOTES];
     *  - jumlah suara tidak diketahui tetapi skor pas 10,0 (hampir selalu artefak satu-dua suara).
     */
    fun trusted(score: Double?, votes: Int?): Double? {
        if (score == null || score <= 0.0) return null
        if (votes != null && votes < MIN_VOTES) return null
        if (votes == null && score >= 10.0) return null
        return score
    }

    /** Urut skor tertinggi dulu (stabil); item tanpa skor di belakang, urutan aslinya tetap. */
    fun <T> rank(items: List<T>, score: (T) -> Double?): List<T> = items.sortedByDescending { score(it) ?: -1.0 }
}
