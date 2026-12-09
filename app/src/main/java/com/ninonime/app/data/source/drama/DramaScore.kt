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

    /** Nama genre TMDB (film + TV) dari ID angka; null bila ID tak dikenal. Sumber yang memberi `genre_ids` hanya mengirim angka. */
    fun tmdbGenre(id: Int): String? = TMDB_GENRES[id]

    private val TMDB_GENRES = mapOf(
        28 to "Action", 12 to "Adventure", 16 to "Animation", 35 to "Comedy", 80 to "Crime", 99 to "Documentary", 18 to "Drama",
        10751 to "Family", 14 to "Fantasy", 36 to "History", 27 to "Horror", 10402 to "Music", 9648 to "Mystery", 10749 to "Romance",
        878 to "Science Fiction", 10770 to "TV Movie", 53 to "Thriller", 10752 to "War", 37 to "Western",
        10759 to "Action & Adventure", 10762 to "Kids", 10763 to "News", 10764 to "Reality", 10765 to "Sci-Fi & Fantasy",
        10766 to "Soap", 10767 to "Talk", 10768 to "War & Politics",
    )

    /**
     * Satu token genre mentah (string/angka) → nama: angka dipetakan lewat [tmdbGenre] (tak dikenal = null), teks dipakai apa adanya.
     * Dipakai untuk elemen `genres` / `genre_ids` yang bisa berupa nama, slug, atau ID.
     */
    fun genreToken(token: String): String? {
        val t = token.trim()
        if (t.isEmpty()) return null
        return t.toIntOrNull()?.let { tmdbGenre(it) } ?: t.takeIf { it.toIntOrNull() == null }
    }

    /** Teks genre tunggal ("Drama, Animation" / "Drama|Animation" / "Drama/Animation") → daftar token yang sudah lewat [genreToken]. */
    fun splitGenres(text: String): List<String> =
        text.split(',', '|', '/', ';').mapNotNull { genreToken(it) }.distinct()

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
