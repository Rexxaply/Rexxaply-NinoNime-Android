package com.ninonime.app.data.source

import java.util.Locale

/**
 * Logika murni (tanpa API Android) untuk Filter Genre di layar Cari (Anime & Donghua): daftar genre aman, aturan maks. 2 genre,
 * pencocokan genre kartu (irisan/AND), dan jendela halaman server. Dipisah supaya bisa diuji di JVM.
 * Genre 18+ TIDAK PERNAH masuk daftar maupun pilihan; Folder 18+ (MATURE) punya jalurnya sendiri.
 */
object GenreLogic {
    const val MAX = 2

    /** Genre dewasa: disaring dari daftar dan dari pilihan apa pun (termasuk yang disusupkan lewat kode). */
    private val ADULT = setOf("hentai", "ecchi", "erotica", "adult", "smut", "uncensored", "nsfw", "porn", "xxx", "18", "mature", "yaoi", "yuri", "gore")

    /** (slug -> nama tampil). Slug sama dengan slug taksonomi situs sumber. */
    val ANIME: List<Pair<String, String>> = listOf(
        "action" to "Action", "adventure" to "Adventure", "comedy" to "Comedy", "demons" to "Demons", "drama" to "Drama", "fantasy" to "Fantasy",
        "game" to "Game", "harem" to "Harem", "historical" to "Historical", "horror" to "Horror", "isekai" to "Isekai", "magic" to "Magic",
        "martial-arts" to "Martial Arts", "mecha" to "Mecha", "military" to "Military", "music" to "Music", "mystery" to "Mystery",
        "parody" to "Parody", "police" to "Police", "psychological" to "Psychological", "romance" to "Romance", "samurai" to "Samurai",
        "school" to "School", "sci-fi" to "Sci-Fi", "seinen" to "Seinen", "shoujo" to "Shoujo", "shounen" to "Shounen",
        "slice-of-life" to "Slice of Life", "space" to "Space", "sports" to "Sports", "super-power" to "Super Power",
        "supernatural" to "Supernatural", "thriller" to "Thriller", "vampire" to "Vampire",
    )

    val DONGHUA: List<Pair<String, String>> = listOf(
        "action" to "Action", "adventure" to "Adventure", "comedy" to "Comedy", "cultivation" to "Cultivation", "demon" to "Demon", "drama" to "Drama",
        "fantasy" to "Fantasy", "game" to "Game", "harem" to "Harem", "historical" to "Historical", "horror" to "Horror", "isekai" to "Isekai",
        "magic" to "Magic", "martial-arts" to "Martial Arts", "mecha" to "Mecha", "military" to "Military", "mystery" to "Mystery",
        "reincarnation" to "Reincarnation", "romance" to "Romance", "school" to "School", "sci-fi" to "Sci-Fi", "slice-of-life" to "Slice of Life",
        "sports" to "Sports", "supernatural" to "Supernatural", "system" to "System", "thriller" to "Thriller", "wuxia" to "Wuxia",
        "xianxia" to "Xianxia", "xuanhuan" to "Xuanhuan",
    )

    fun slug(s: String): String = s.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "-").trim('-')

    fun isAdult(s: String): Boolean = slug(s).let { it in ADULT || it.startsWith("hentai") || it.startsWith("18-") }

    /** Daftar genre yang boleh ditampilkan (tanpa 18+) untuk satu kategori. */
    fun listFor(donghua: Boolean): List<Pair<String, String>> = (if (donghua) DONGHUA else ANIME).filterNot { isAdult(it.first) }

    /** Pilihan bersih: slug, tanpa kembar, tanpa genre 18+, paling banyak [MAX] (urutan pilihan dipertahankan). */
    fun normalize(sel: List<String>): List<String> = sel.map(::slug).filter { it.isNotEmpty() && !isAdult(it) }.distinct().take(MAX)

    /** Alih pilihan satu genre: dilepas bila sudah dipilih; ditambah bila masih < [MAX]; selain itu pilihan tak berubah. */
    fun toggle(sel: List<String>, genre: String): List<String> {
        val s = slug(genre)
        val cur = normalize(sel)
        return when {
            s.isEmpty() || isAdult(s) -> cur
            s in cur -> cur - s
            cur.size >= MAX -> cur
            else -> cur + s
        }
    }

    /** Teks chip: "Genre" | "Action" | "Action · Fantasy" (nama dari [names], jika tak ada: slug dirapikan). */
    fun chipLabel(sel: List<String>, names: Map<String, String>): String {
        val n = normalize(sel).map { names[it] ?: it.split('-').joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercase() } } }
        return if (n.isEmpty()) "Genre" else n.joinToString(" · ")
    }

    /** Kartu cocok bila SEMUA genre terpilih ada di genre kartu (irisan/AND). */
    fun matchesAll(cardGenres: List<String>, sel: List<String>): Boolean {
        if (sel.isEmpty()) return true
        val have = cardGenres.map(::slug).toSet()
        return sel.all { it in have }
    }

    /**
     * Saring [items]: kartu BER-metadata genre harus cocok semua; kartu tanpa metadata lolos hanya bila kuncinya ada di himpunan kunci
     * SETIAP genre di [unverified] ([keySets]: slug -> kunci daftar genre itu) - pengganti metadata tanpa permintaan per kartu.
     * [unverified] = genre yang belum dijamin server (genre pertama pada daftar tanpa kata kunci sudah dijamin server).
     */
    fun <T> intersect(items: List<T>, sel: List<String>, genresOf: (T) -> List<String>, keyOf: (T) -> String,
                      unverified: List<String>, keySets: Map<String, Set<String>>): List<T> {
        if (sel.isEmpty()) return items
        return items.filter { a ->
            val g = genresOf(a)
            if (g.isNotEmpty()) matchesAll(g, sel) else unverified.all { u -> keySets[u]?.contains(keyOf(a)) == true }
        }
    }

    /** Halaman server yang dibaca untuk halaman logis [page]: 1 genre = 1 halaman; 2 genre = 3 halaman server; kata kunci + genre = 2. */
    fun window(page: Int, genreCount: Int, hasQuery: Boolean): IntRange {
        val p = page.coerceAtLeast(1)
        val n = when { genreCount >= 2 && !hasQuery -> 3; genreCount >= 1 && hasQuery -> 2; else -> 1 }
        return ((p - 1) * n + 1)..(p * n)
    }
}
