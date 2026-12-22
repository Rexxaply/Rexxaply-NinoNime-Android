package com.ninonime.app.data

/**
 * Aturan tag Folder 18+: label genre yang dianggap sensitif disembunyikan dari daftar tag judul,
 * tetapi judulnya tetap ada di aplikasi (tidak disaring dari daftar, pencarian, Info, maupun stream).
 * Murni (tanpa API Android), diuji jvm-tests.
 */
object MatureGuard {
    private val HIDDEN_TAGS = setOf("loli", "lolicon", "lolita", "shota", "shotacon")

    /** true bila tag genre ini tidak ditampilkan di aplikasi. */
    fun hiddenGenre(tag: String): Boolean = tag.trim().lowercase() in HIDDEN_TAGS

    /** Buang tag yang disembunyikan dari daftar genre sebuah judul. */
    fun filterGenres(genres: List<String>): List<String> = genres.filterNot(::hiddenGenre)
}
