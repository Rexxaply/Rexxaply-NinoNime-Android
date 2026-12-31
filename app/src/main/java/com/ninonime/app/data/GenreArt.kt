package com.ninonime.app.data

/**
 * Ikon untuk "Genre Pilihan" Ninokuu dan Drama & Film (murni, diuji di jvm-tests). Nama genre tiap sumber ditulis berbeda-beda
 * ("Sci-Fi", "Science Fiction", "Action & Adventure"), jadi dicocokkan tanpa spasi dan tanda baca. Kunci "x" = `res/drawable/ic_genre_x.xml`;
 * pasangannya ke R.drawable ada di `ui/common/GenreChip.kt`.
 */
object GenreArt {
    const val OTHER = "other"

    /** Kunci ikon ke nama genre yang memakainya. */
    private val NAMES: Map<String, List<String>> = mapOf(
        "action" to listOf("Action", "Fight", "Super Power"), "adventure" to listOf("Adventure", "Travel", "Survival"),
        "animation" to listOf("Animation", "Anime"), "biography" to listOf("Biography", "Biopic"), "comedy" to listOf("Comedy", "Parody", "Sitcom"),
        "crime" to listOf("Crime", "Police", "Detective", "Film-Noir"), "documentary" to listOf("Documentary"),
        "drama" to listOf("Drama", "Tragedy"), "family" to listOf("Family"),
        "fantasy" to listOf("Fantasy", "Dark Fantasy"), "game" to listOf("Game", "Games", "Video Games", "System"),
        "historical" to listOf("Historical", "History", "Costume"), "horror" to listOf("Horror"),
        "isekai" to listOf("Isekai"), "kids" to listOf("Kids", "Children"), "legal" to listOf("Legal", "Law"),
        "magic" to listOf("Magic", "Magical Girls"), "martial" to listOf("Martial Arts", "Martial Art"), "mecha" to listOf("Mecha", "Tokusatsu"),
        "medical" to listOf("Medical"), "murim" to listOf("Murim", "Wuxia", "Xianxia", "Xuanhuan", "Cultivation", "Samurai", "Sword Fight", "Sword Master"),
        "music" to listOf("Music", "Musical"), "mystery" to listOf("Mystery", "Suspense"), "news" to listOf("News"),
        "psychological" to listOf("Psychological"), "reality" to listOf("Reality", "Reality TV", "Reality-TV"),
        "reincarnation" to listOf("Reincarnation", "Regression", "MC Rebirth", "Time Travel"), "romance" to listOf("Romance", "Love"),
        "school" to listOf("School Life", "School", "Academy", "Youth"), "scifi" to listOf("Sci-Fi", "Science Fiction", "Space"),
        "show" to listOf("Game Show", "Variety"), "slice" to listOf("Slice of Life", "Slow Life", "Life"), "soap" to listOf("Soap", "Melodrama"),
        "sports" to listOf("Sports", "Sport"), "supernatural" to listOf("Supernatural", "Supranatural", "Ghosts", "Demons", "Vampire"),
        "talk" to listOf("Talk", "Talk Show"), "thriller" to listOf("Thriller"), "tv" to listOf("TV Movie", "TV Series", "TV Show"),
        "war" to listOf("War", "Military"), "western" to listOf("Western"),
    )
    private val BY_NAME: Map<String, String> = NAMES.flatMap { (icon, names) -> names.map { flat(it) to icon } }.toMap()

    /** Semua kunci ikon, termasuk [OTHER]. */
    val ICONS: Set<String> = NAMES.keys + OTHER

    private fun flat(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    /** Kunci ikon sebuah genre. Genre gabungan ("Sci-Fi & Fantasy") memakai ikon genre pertamanya; yang tidak dikenal = [OTHER]. */
    fun icon(name: String): String =
        BY_NAME[flat(name)] ?: name.split('&', '/', ',').firstNotNullOfOrNull { BY_NAME[flat(it)] } ?: OTHER

    /** Genre Pilihan di Beranda Ninokuu, menurut urutan tampil. Tanpa genre 18+. */
    val COMIC = listOf(
        "Action", "Fantasy", "Adventure", "Isekai", "Comedy", "Romance", "Drama", "Martial Arts", "School Life", "Slice of Life", "Magic", "Mystery",
        "Supernatural", "Horror", "Psychological", "Thriller", "Sci-Fi", "Historical", "Sports", "Game", "Murim", "Reincarnation", "Mecha", "Music",
    )
    /** Tulisan lain di sumber komik untuk genre yang sama. */
    private val SAME = mapOf(
        "Martial Arts" to listOf("Martial Art"), "School Life" to listOf("School"), "Sci-Fi" to listOf("Science Fiction"),
        "Historical" to listOf("History"), "Sports" to listOf("Sport"), "Supernatural" to listOf("Supranatural"), "Game" to listOf("Games", "Video Games"),
    )

    /** Genre milik sumber ([list]) untuk satu nama di [COMIC] atau tulisan di Info komik ("School" = "School Life"); null = sumber itu tidak punya genrenya. */
    fun <T> find(list: List<T>, label: String, name: (T) -> String): T? =
        (listOf(label) + SAME.map { (k, v) -> v + k }.firstOrNull { g -> g.any { flat(it) == flat(label) } }.orEmpty()).firstNotNullOfOrNull { l -> list.firstOrNull { flat(name(it)) == flat(l) } }
}
