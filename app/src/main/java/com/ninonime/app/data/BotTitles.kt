package com.ninonime.app.data

/**
 * Judul di jawaban NinoBot (murni, uji BotTitlesTest). Server menulisnya di antara tanda kutip supaya aplikasi lama tetap enak dibaca; di sini
 * menjadi "#Judul" yang bisa diketuk. Nomor judulnya belum diketahui, jadi dicari di sumber saat diketuk ([TitleFind]).
 */
object BotTitles {
    private val QUOTED = Regex("(?<![\\p{L}\\p{N}\"])\"([^\"\\s][^\"\\n]{0,78}[^\"\\s])\"")

    /** Isi pesan dengan "#Judul", dan judul-judulnya dari yang terpanjang ("#Naruto" tidak boleh memotong "#Naruto Shippuuden"). */
    fun split(body: String): Pair<String, List<String>> {
        val found = LinkedHashSet<String>()
        val text = QUOTED.replace(body) { m -> val t = m.groupValues[1].trim().trimEnd(',', '.'); if (t.none(Char::isLetterOrDigit)) m.value else { found += t; "#$t" + m.groupValues[1].trim().substring(t.length) } }
        return text to found.sortedByDescending { it.length }
    }

    /** Nama untuk dicari: tanpa tahun di belakang, dan bila ditulis "A/B" keduanya dicoba. */
    fun names(title: String): List<String> {
        val t = title.replace(Regex("""\s*\((19|20)\d{2}\)\s*$"""), "").trim()
        return (listOf(t) + t.split('/').map { it.trim() }.filter { it.length >= 3 }).filter { it.isNotEmpty() }.distinct()
    }
}
