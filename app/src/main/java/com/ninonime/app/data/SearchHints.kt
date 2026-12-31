package com.ninonime.app.data

/** Judul contoh di kolom Cari yang "diketik" lalu dihapus bergantian (murni, diuji jvm-tests). Gambarnya di `ui/common/TypingHint.kt`. */
object SearchHints {
    const val LEAD = "Cari "
    private const val MAX = 26
    private val BRACKET = Regex("""\s*[(\[【].*?[)\]】]""")
    private val SEASON = Regex("""\s+(?:Season\s*\d+|\d+(?:st|nd|rd|th)\s+Season|Part\s*\d+|Cour\s*\d+|S\d+|(?:Sub|Subtitle)\s+Indo(?:nesia)?|BD|Batch)\b.*$""", RegexOption.IGNORE_CASE)

    /** Judul ringkas seperti yang biasa diketik orang; kosong = terlalu panjang untuk kolomnya. */
    fun short(title: String): String {
        val t = title.replace(BRACKET, "").replace(SEASON, "").trim()
        val cut = listOf(": ", " - ", " – ", " ~").map { t.indexOf(it) }.filter { it >= 3 }.minOrNull()
        val s = (if (cut != null) t.substring(0, cut) else t).trim().trimEnd(':', '-', ',', '.')
        return if (s.length in 2..MAX) s else ""
    }

    /** Selang-seling terbaru dan terpopuler, tanpa kembar. */
    fun titles(latest: List<String>, popular: List<String>, max: Int = 12): List<String> {
        val a = latest.map(::short).filter { it.isNotEmpty() }; val b = popular.map(::short).filter { it.isNotEmpty() }
        val out = LinkedHashMap<String, String>()
        for (i in 0 until maxOf(a.size, b.size)) {
            a.getOrNull(i)?.let { out.putIfAbsent(it.lowercase(), it) }; b.getOrNull(i)?.let { out.putIfAbsent(it.lowercase(), it) }
            if (out.size >= max) break
        }
        return out.values.take(max)
    }

    /** Potongan [text] sampai huruf ke-[n]; huruf yang memakai dua kode (emoji, kanji langka) tidak pernah terbelah. */
    fun part(text: String, n: Int): String {
        val all = text.codePointCount(0, text.length)
        return if (n >= all) text else text.substring(0, text.offsetByCodePoints(0, n.coerceAtLeast(0)))
    }
    fun length(text: String): Int = text.codePointCount(0, text.length)
}
