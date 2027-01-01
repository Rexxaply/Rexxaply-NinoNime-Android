package com.ninonime.app.data

import com.ninonime.app.data.source.TitleNorm
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/** Satu anime dari sebuah manga. [titles] = romaji lalu Inggris, [more] = judul asli dan sinonim, [start] = yyyymmdd (0 = belum diketahui). */
data class Adaptation(val id: Int, val titles: List<String>, val more: List<String>, val format: String, val status: String, val start: Int, val china: Boolean = false) {
    val aired get() = status in AIRED
    val movie get() = format == "MOVIE"
    val season get() = titles.maxOfOrNull { AnimeNextLogic.key(it).substringAfter("|s", "").takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 1 } ?: 1
    private companion object { val AIRED = setOf("FINISHED", "RELEASING", "HIATUS") }
}

/**
 * Logika murni tombol "Tonton Animenya" (dites di jvm-tests): mengenali manga di AniList dari judul di sumber Ninokuu, memilih anime yang dibuka,
 * dan memastikan judul di sumber NinoNime memang anime itu, lengkap dengan season-nya.
 */
object AnimeNextLogic {
    private fun JsonObject.o(k: String) = this[k] as? JsonObject
    private fun JsonObject.a(k: String) = (this[k] as? JsonArray).orEmpty()
    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull.orEmpty()
    private fun JsonObject.i(k: String) = (this[k] as? JsonPrimitive)?.intOrNull ?: 0
    private fun JsonObject.media(k: String) = o("data")?.o(k)?.get("media")?.let { it as? JsonArray }?.mapNotNull { it as? JsonObject }
    private fun JsonObject.main() = listOf("romaji", "english").mapNotNull { o("title")?.s(it)?.trim()?.ifEmpty { null } }.distinctBy { it.lowercase() }
    private fun JsonObject.others() = (listOf(o("title")?.s("native").orEmpty()) + a("synonyms").mapNotNull { (it as? JsonPrimitive)?.contentOrNull }).filter { it.isNotBlank() }

    private val COMIC = setOf("MANGA", "ONE_SHOT", "NOVEL")
    private val SHOWN = setOf("TV", "TV_SHORT", "ONA", "MOVIE")
    // manga dari novel dan manhua lazim ditautkan sebagai ALTERNATIVE, bukan ADAPTATION
    private val LINK = setOf("ADAPTATION", "ALTERNATIVE")
    private val NOT_FROM_COMIC = setOf("ORIGINAL", "VIDEO_GAME", "LIVE_ACTION")
    private val PROMO = Regex("""\b(?:PV|CM)\b""")
    private val PART = Regex("""[\s:–-]*\(?\b(?:part|season|musim)\s*\d+\)?\s*$""", RegexOption.IGNORE_CASE)

    private fun names(title: String) = listOf(title.trim(), PART.replace(title, "").trim()).filter { it.isNotEmpty() }.distinct()

    /** Kata kunci untuk AniList: judul utuh, lalu dua kata berarti pertamanya (ejaan "da kedo" tidak dikenali di sana). */
    fun queries(title: String): List<String> {
        val t = names(title).lastOrNull() ?: return emptyList()
        return listOf(t, MangaMatch.words(listOf(t)).short).map { MangaMatch.plain(it).replace(Regex("""[^\p{L}\p{M}\p{N}]+"""), " ").trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
    }

    /** Anime dari komik berjudul [title], urut tayang. null = komiknya tidak dikenali di jawaban ini; kosong = dikenali, tetapi tidak punya anime. */
    fun parse(root: JsonObject, title: String): List<Adaptation>? {
        val want = names(title)
        fun grade(m: JsonObject) = MangaMatch(MangaRel(m.i("id"), m.main(), more = m.others())).let { g -> want.maxOf { g.grade(it) } }
        val comics = root.media("m") ?: return null
        val hits = comics.filter { it.s("format") in COMIC && it.s("isAdult") != "true" }.map { it to grade(it) }.filter { it.second > 0 }
        val top = hits.maxOfOrNull { it.second }
        if (top != null) return hits.filter { it.second == top }.map { (m, _) -> linked(m) to (m.s("format") == "NOVEL") }
            .sortedWith(compareBy({ it.first.isEmpty() }, { it.second })).first().first
        // manganya tidak terdaftar (mis. hanya novelnya): animenya sendiri yang dicocokkan, beserta season lainnya
        val shows = root.media("a").orEmpty().filter { it.s("source") !in NOT_FROM_COMIC }
        val seeds = shows.map { it to grade(it) }.filter { it.second > 0 }
        val best = seeds.maxOfOrNull { it.second } ?: return null
        val bases = seeds.filter { it.second == best }.flatMap { it.first.main() }.map { key(it).substringBefore('|') }.toSet()
        return order(shows.filter { m -> m.main().any { key(it).substringBefore('|') in bases } }.mapNotNull { one(it, it.s("countryOfOrigin") == "CN") })
    }

    private fun linked(m: JsonObject): List<Adaptation> = order(m.o("relations")?.a("edges").orEmpty().mapNotNull { it as? JsonObject }
        .filter { it.s("relationType").uppercase() in LINK }.mapNotNull { it.o("node") }.filter { it.s("type") == "ANIME" }.mapNotNull { one(it, m.s("countryOfOrigin") == "CN") })

    private fun one(n: JsonObject, china: Boolean): Adaptation? {
        val names = n.main(); val id = n.i("id")
        if (id == 0 || names.isEmpty() || n.s("isAdult") == "true" || names.any(PROMO::containsMatchIn)) return null
        // belum tayang sering belum punya format
        if (n.s("format") !in SHOWN && !(n.s("format").isEmpty() && n.s("status") == "NOT_YET_RELEASED")) return null
        val d = n.o("startDate"); val y = d?.i("year") ?: 0
        return Adaptation(id, names, n.others().take(6), n.s("format"), n.s("status"), if (y == 0) 0 else y * 10_000 + (d?.i("month") ?: 0) * 100 + (d?.i("day") ?: 0), china)
    }

    private fun order(l: List<Adaptation>) = l.distinctBy { it.id }.sortedBy { if (it.start == 0) Int.MAX_VALUE else it.start }.take(12)

    /** Yang dibuka bila belum pernah ditonton: season pertama yang sudah tayang; film hanya bila tidak ada serinya. */
    fun first(l: List<Adaptation>): Adaptation? = l.filter { it.aired }.let { a -> a.firstOrNull { it.format == "TV" } ?: a.firstOrNull { !it.movie } ?: a.firstOrNull() }

    /** Keterangan bila semuanya belum tayang; null = tidak ada yang perlu dikatakan. */
    fun soon(l: List<Adaptation>): String? {
        if (l.any { it.aired }) return null
        val next = l.filter { it.status == "NOT_YET_RELEASED" }.ifEmpty { return null }
        return next.firstOrNull { it.start > 0 }?.let { "Anime tayang ${it.start / 10_000}" } ?: "Anime sedang disiapkan"
    }

    fun key(title: String): String = TitleNorm.key(AnimeExtrasLogic.canon(AnimeExtrasLogic.cleanQuery(title)))
    private fun tag(title: String) = key(title).substringAfter('|', "")

    const val EXACT = 2
    /** Judulnya dipotong atau berbeda sedikit; dipastikan dulu lewat AniList sebelum dibuka. */
    const val LOOSE = 1

    /** Judul di sumber NinoNime adalah anime [a] di season yang sama: [EXACT], [LOOSE], atau 0. */
    fun same(a: Adaptation, title: String, alt: String = "", type: String = ""): Int {
        if (type.isNotBlank() && type.equals("Movie", true) != a.movie || type.uppercase().let { it in setOf("OVA", "SPECIAL", "MUSIC") && it != a.format }) return 0
        val cand = (listOf(title, alt) + alt.split(',', ';', '/', '|', '\n')).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val more = a.more.filter { m -> MangaMatch.letters(m).let { l -> l.length >= if (l.all { c -> c.code < 0x250 }) 8 else 4 } }
        val keys = (a.titles + more).map(::key).filter { it.isNotEmpty() }.toSet(); val letters = a.titles.map { MangaMatch.letters(it) }
        if (cand.any { key(it) in keys || MangaMatch.letters(it).let { l -> l.isNotEmpty() && l in letters } }) return EXACT
        val near = cand.any { c -> a.titles.any { n -> tag(c) == tag(n) && (TitleNorm.isCutTitle(c, n) || TitleNorm.isCutTitle(n, c) || MangaMatch(MangaRel(a.id, listOf(n))).grade(c) > 0) } }
        return if (near) LOOSE else 0
    }

    /** Riwayat terbaru ([entries] urut terbaru) yang berisi salah satu anime ini. Judul yang cocok ke lebih dari satu season dilewati. */
    fun <T> watched(l: List<Adaptation>, entries: List<T>, title: (T) -> String): Pair<Adaptation, T>? {
        val open = l.filter { it.aired }
        for (e in entries) {
            val g = open.map { it to same(it, title(e)) }
            val hit = g.firstOrNull { it.second == EXACT } ?: g.filter { it.second == LOOSE }.singleOrNull() ?: continue
            return hit.first to e
        }
        return null
    }

    fun encode(l: List<Adaptation>): String = buildJsonArray {
        fun arr(v: List<String>) = buildJsonArray { v.forEach { add(JsonPrimitive(it)) } }
        l.forEach { a -> add(buildJsonObject { put("i", a.id); put("t", arr(a.titles)); put("m", arr(a.more)); put("f", a.format); put("s", a.status); put("d", a.start); put("c", a.china) }) }
    }.toString()

    fun decode(j: JsonArray): List<Adaptation> = j.mapNotNull { it as? JsonObject }.map { o ->
        fun arr(k: String) = o.a(k).mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        Adaptation(o.i("i"), arr("t"), arr("m"), o.s("f"), o.s("s"), o.i("d"), o.s("c") == "true")
    }.filter { it.id != 0 && it.titles.isNotEmpty() }
}
