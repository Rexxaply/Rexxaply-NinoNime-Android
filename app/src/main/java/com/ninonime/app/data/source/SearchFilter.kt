package com.ninonime.app.data.source

import java.text.Normalizer
import java.util.Locale

/**
 * Saringan hasil pencarian yang seragam untuk semua sumber (Komik & Tontonan). Berkas MURNI (dites di jvm-tests).
 *
 * Banyak situs mencari secara longgar (OR): "isekai ntr" ikut mengembalikan semua judul yang cuma memuat "isekai".
 * Di sini berlaku AND: item lolos hanya bila SETIAP kata kueri ada di salah satu teks item (judul, judul alternatif, slug).
 *  - Normalisasi: huruf kecil, aksen dibuang, tanda baca jadi spasi, spasi dirapikan ("Re:Zero" = "re zero").
 *  - Kata kueri harus sama dengan sebuah kata di teks. Awalan hanya diterima untuk kata terakhir (mungkin belum selesai diketik) dan
 *    kata sepanjang 4 huruf atau lebih ("isek" cocok "isekai"); "ore no" TIDAK cocok "Orenji Nobita", "ntr" TIDAK cocok "entrance".
 *    Angka selalu harus sama: "2" tidak cocok "20".
 *  - Kata yang ditulis rapat tetap cocok: "rezero" ketemu "Re:Zero", tetapi harus mulai di awal kata ("hero" tidak cocok "The Road").
 *  - Urutan: judul sama persis → judul memuat frasa utuh → teks lain memuat frasa utuh → semua katanya utuh → sisanya; urutan asli
 *    sumber dipertahankan di dalam tiap kelompok.
 */
object SearchFilter {
    private val NON_WORD = Regex("""[^\p{L}\p{N}]+""")
    private val MARKS = Regex("""\p{M}+""")

    /** Teks dinormalisasi: "  Re:ZERO —  Starting  " → "re zero starting". */
    fun normalize(s: String): String =
        NON_WORD.replace(MARKS.replace(Normalizer.normalize(s, Normalizer.Form.NFKD), "").lowercase(Locale.ROOT), " ").trim()

    /** Kata-kata kueri (tanpa token kosong, tanpa duplikat). */
    fun tokens(query: String): List<String> = normalize(query).split(' ').filter { it.isNotEmpty() }.distinct()

    /** Slug/ID ("isekai-ntr_shinyuu", ".../manga/isekai-ntr/") jadi teks yang bisa dicari; bagian alamat (https, domain) dibuang. */
    fun slugText(id: String): String =
        id.substringAfter("://", id).let { if ('/' in it && "://" in id) it.substringAfter('/') else it }

    private fun matches(tokens: List<String>, compactQuery: String, texts: List<String>): Boolean {
        val words = texts.flatMap { it.split(' ') }.filter { it.isNotEmpty() }
        if (tokens.withIndex().all { (i, t) -> t in words || prefixOk(t, i == tokens.lastIndex) && words.any { it.startsWith(t) } }) return true
        // kueri rapat ("rezero", "onepiece") terhadap teks berspasi, mulai dari awal salah satu katanya
        return compactQuery.length >= 4 && texts.any { t -> t.indices.any { i -> (i == 0 || t[i - 1] == ' ') && t.substring(i).replace(" ", "").let { it.startsWith(compactQuery) && !splitsNumber(it, compactQuery) } } }
    }

    private fun splitsNumber(text: String, q: String) = q.last().isDigit() && text.getOrNull(q.length)?.isDigit() == true
    private fun prefixOk(token: String, last: Boolean) = (last || token.length >= 4) && !token.all { it.isDigit() }

    private fun containsPhrase(text: String, phrase: String): Boolean =
        text == phrase || text.startsWith("$phrase ") || text.endsWith(" $phrase") || text.contains(" $phrase ")

    /**
     * Saring [items] dengan logika AND terhadap [query]. [title] = judul utama; [extra] = teks lain yang ikut dicocokkan
     * (judul alternatif, slug). Kueri kosong / tanpa kata → [items] apa adanya.
     */
    fun <T> filter(query: String, items: List<T>, title: (T) -> String, extra: (T) -> List<String> = { emptyList() }): List<T> {
        val tk = tokens(query)
        if (tk.isEmpty()) return items
        val phrase = tk.joinToString(" ")
        val compact = phrase.replace(" ", "")
        data class Hit<T>(val item: T, val rank: Int, val pos: Int)
        val hits = ArrayList<Hit<T>>(items.size)
        items.forEachIndexed { i, it ->
            val t = normalize(title(it))
            val others = extra(it).map(::normalize).filter { s -> s.isNotEmpty() }
            if (!matches(tk, compact, listOf(t) + others)) return@forEachIndexed
            val rank = when {
                t == phrase -> 0
                containsPhrase(t, phrase) -> 1
                others.any { o -> o == phrase || containsPhrase(o, phrase) } -> 2
                (t + " " + others.joinToString(" ")).split(' ').containsAll(tk) -> 3
                else -> 4
            }
            hits.add(Hit(it, rank, i))
        }
        return hits.sortedWith(compareBy({ it.rank }, { it.pos })).map { it.item }
    }
}
