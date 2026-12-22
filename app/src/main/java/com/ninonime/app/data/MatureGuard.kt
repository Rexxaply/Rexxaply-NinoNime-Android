package com.ninonime.app.data

/**
 * Batas Folder 18+: judul yang tokohnya di bawah umur atau berlatar anak sekolah tidak pernah ditampilkan, dicari, maupun dibuka.
 * Diperiksa di sumbernya (kartu, pencarian, dan halaman Info), jadi berlaku untuk semua layar. Lebih baik terlalu ketat daripada lolos.
 * Murni (tanpa API Android), diuji jvm-tests.
 */
object MatureGuard {
    private val WORDS = setOf(
        "loli", "lolicon", "lolita", "shota", "shotacon", "schoolgirl", "schoolgirls", "schoolboy", "school", "student", "students", "underage", "minor", "teen", "teens",
        "teenager", "child", "children", "kid", "kids", "jk", "jc", "js", "gakusei", "gakuen", "joshikousei", "siswi", "siswa", "pelajar", "murid", "sekolah", "sma", "smp", "smk", "remaja", "bocah",
    )
    private val PHRASES = listOf("joshi kousei", "joshi kosei", "di bawah umur", "dibawah umur", "anak kecil", "anak anak")
    private val SPLIT = Regex("[^a-z0-9]+")

    private fun hit(s: String): Boolean {
        val words = s.lowercase().split(SPLIT).filter { it.isNotEmpty() }
        if (words.any { it in WORDS }) return true
        val line = words.joinToString(" ", " ", " ")
        return PHRASES.any { " $it " in line }
    }

    fun blocked(title: String, genres: List<String> = emptyList(), text: String = ""): Boolean = hit(title) || genres.any(::hit) || hit(text)
    fun blocked(a: AnimeText): Boolean = blocked(a.title + " " + a.alt, a.genres, a.synopsis)

    /** Bagian judul yang diperiksa (supaya berkas ini tidak bergantung pada kelas Anime yang memakai API Android). */
    class AnimeText(val title: String, val alt: String, val genres: List<String>, val synopsis: String)
}
