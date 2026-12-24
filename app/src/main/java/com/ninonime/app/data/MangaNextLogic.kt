package com.ninonime.app.data

import com.ninonime.app.data.komik.KomikBackup
import com.ninonime.app.data.source.TitleNorm
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Manga di balik sebuah anime. [titles] = judul yang dipakai mencocokkan ke sumber Ninokuu (romaji lalu Inggris). */
data class MangaRel(val id: Int, val titles: List<String>, val cover: String = "")

/** Chapter [ch] = lanjutan setelah animenya; [jumps] = animenya melompati sebagian chapter sebelum itu. */
data class MangaFrom(val ch: String, val jumps: Boolean)

/**
 * Logika murni pintasan "Lanjut ke Manga" (dites di jvm-tests): memilih manga dari relasi AniList, dan membaca batas adaptasi tiap season dari
 * MangaBaka. Batasnya hanya dipakai bila season-nya pasti; ragu berarti null, karena salah chapter lebih buruk daripada tanpa chapter.
 */
object MangaNextLogic {
    private fun JsonObject.o(k: String) = this[k] as? JsonObject
    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull

    private val RELATED = listOf("SOURCE", "ADAPTATION", "ALTERNATIVE")

    /** `Media.relations.edges` → manga utamanya; novel, spin-off, dan manga 18+ dilewati. */
    fun parseManga(root: JsonObject): MangaRel? {
        val edges = root.o("data")?.o("Media")?.o("relations")?.get("edges") as? JsonArray ?: return null
        return edges.mapNotNull { it as? JsonObject }.mapNotNull { e ->
            val n = e.o("node") ?: return@mapNotNull null
            val rank = RELATED.indexOf(e.s("relationType").orEmpty().uppercase())
            if (rank < 0 || n.s("type") != "MANGA" || n.s("format") !in setOf("MANGA", "ONE_SHOT") || n.s("isAdult") == "true") return@mapNotNull null
            val id = n.s("id")?.toIntOrNull() ?: return@mapNotNull null
            val titles = listOf("romaji", "english").mapNotNull { n.o("title")?.s(it)?.trim()?.ifEmpty { null } }.distinctBy(KomikBackup::normQ)
            if (titles.isEmpty()) null else rank to MangaRel(id, titles, n.o("coverImage")?.s("large").orEmpty())
        }.minByOrNull { it.first }?.second
    }

    /** Judul di sumber benar-benar judul yang sama: seluruhnya, atau salah satu judul lainnya. "X Anthology" bukan "X". */
    fun same(titles: List<String>, title: String, alt: String = ""): Boolean {
        val want = titles.map(KomikBackup::normQ).filter { it.isNotEmpty() }
        return (listOf(title) + alt.split(',', ';', '/', '|', '\n')).any { KomikBackup.normQ(it) in want }
    }

    private val PART = Regex("""\b(?:part|cour)\s*(\d)\b|\b(\d)(?:st|nd|rd|th)\s+cour\b""", RegexOption.IGNORE_CASE)
    private fun partOf(title: String): Int? = PART.find(title)?.let { m -> m.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.toIntOrNull() }
    private fun seasonOf(title: String): Int = TitleNorm.key(PART.replace(title, " ")).substringAfter("|s", "").takeWhile { it.isDigit() }.toIntOrNull() ?: 1

    private val BOUND = Regex("""Chap\.?\s*(\d+(?:\.\d+)?)(\s*Page\s*\d+)?\s*(?:\(([^)]*)\))?""", RegexOption.IGNORE_CASE)
    private val LABEL = Regex("""^S(\d+)(?:P(\d+))?(?!\d)""", RegexOption.IGNORE_CASE)
    private val JUMPS = Regex("""skip|out of order|non-?linear|rearrange""", RegexOption.IGNORE_CASE)

    private val NUMBER = Regex("""\d+(?:\.\d+)?""")

    /**
     * Chapter lanjutan dari teks batas MangaBaka, mis. "Vol 7, Chap 60 (S1) / Vol 9, Chap 80 (S2)" + season 1 → 61.
     * [titles] = judul anime ini; [relations] dari AniList: anime yang punya prekuel tanpa nomor season, atau yang season-nya masih bersambung ke
     * part berikutnya, tidak bisa dipastikan → null. "Chap 181 Page 14" berarti chapter itu baru sebagian ditayangkan, jadi dibaca dari 181.
     */
    fun next(end: String, titles: List<String>, type: String, relations: List<RelatedAnime>): MangaFrom? {
        val names = titles.filter { it.isNotBlank() }
        if (end.isBlank() || names.isEmpty() || type.uppercase() in setOf("MOVIE", "OVA", "SPECIAL", "MUSIC")) return null
        val season = names.maxOf(::seasonOf); val part = names.firstNotNullOfOrNull(::partOf)
        if (season == 1 && part == null && relations.any { it.relation == "Prequel" && it.format in MAIN }) return null
        if (relations.any { r -> r.relation == "Sequel" && partOf(r.title)?.let { it > (part ?: 1) } == true && seasonOf(r.title) == season }) return null
        val bounds = BOUND.findAll(end).toList()
        val hit = bounds.firstOrNull { m ->
            val l = LABEL.find(m.groupValues[3].trim())
            if (l == null) return@firstOrNull m.groupValues[3].isBlank() && bounds.size == 1 && season == 1 && part == null
            val p = l.groupValues[2].toIntOrNull()
            l.groupValues[1].toInt() == season && (p ?: 1) == (part ?: 1).let { if (p == null && it == 2) 1 else it }
        } ?: return null
        val n = hit.groupValues[1].toDouble().toInt()
        val from = if (hit.groupValues[2].isNotBlank()) n else n + 1
        // "Skips Chap 62.5, 78" hanya berarti untuk season yang sudah melewatinya; tanpa nomor berlaku untuk semuanya
        val skipped = JUMPS.find(end)?.let { m -> NUMBER.findAll(end.substring(m.range.first)).map { it.value.toDouble() }.toList() }
        return MangaFrom("$from", skipped != null && (skipped.isEmpty() || skipped.any { it < from }))
    }

    private val MAIN = setOf("TV", "TV Short", "ONA")

    /** Chapter [ch] ada di antara nomor chapter sumbernya; [more] = daftarnya masih bersambung ke chapter yang lebih awal. */
    fun has(numbers: List<String>, ch: String, more: Boolean): Boolean {
        val all = numbers.mapNotNull { it.trim().replace(',', '.').toDoubleOrNull() }; val n = ch.toDoubleOrNull() ?: return false
        return all.any { it.toInt() == n.toInt() } || (more && all.isNotEmpty() && n < all.min())
    }
}
