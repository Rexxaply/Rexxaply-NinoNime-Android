package com.ninonime.app.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/** Satu lagu di Radio (versi TV dari AnimeThemes). [ani] = nomor AniList animenya, 0 = tidak diketahui. [fame] = seberapa dikenal animenya, -1 = tidak diketahui. */
data class RadioSong(
    val id: Int, val kind: ThemeKind, val no: Int, val title: String, val artist: String, val anime: String, val alt: String, val year: Int,
    val audio: String, val cover: String, val ani: Int, val tv: Boolean = true, val fame: Int = -1,
) {
    val use: String get() = (if (kind == ThemeKind.OP) "Opening" else "Ending") + if (no > 1) " $no" else ""
    /** Baris kecil di bawah judul lagu. */
    val from: String get() = listOfNotNull(anime.ifEmpty { null }, year.takeIf { it > 0 }?.toString()).joinToString(" · ")
}

enum class RadioStation(val label: String, val kind: ThemeKind? = null, val since: Int? = null, val until: Int? = null) {
    MINE("Untukmu"), MIX("Campuran"), OPENING("Opening", ThemeKind.OP), ENDING("Ending", ThemeKind.ED),
    Y2020("2020-an", since = 2020, until = 2029), Y2010("2010-an", since = 2010, until = 2019), OLD("Nostalgia", until = 2009), LIKED("Disukai"),
}

/** Keterangan anime dari AniList: sampul, seberapa dikenal, dan apakah untuk dewasa. */
data class RadioInfo(val cover: String, val fame: Int, val adult: Boolean)

/** Aturan Radio anime tanpa jaringan dan tanpa tampilan. Dipakai juga oleh PC (bersama.txt). */
object RadioLogic {
    /** Anime yang disimpan paling sedikit sebanyak ini pengguna AniList dianggap dikenal. */
    const val KNOWN = 20_000

    private const val THEME = "id type sequence song{title{romaji native} staff{role alias artist{name{main}}}} entries{nsfw spoiler videos{nodes{audio{link}}}}"
    private const val ANIME = "year format title{romaji english} imagesV2{facet link} resourcesV2{site externalId}"
    const val SHUFFLE = "query(\$n:Int!,\$i:ThemeShuffleInput){themeShuffle(first:\$n,input:\$i){$THEME anime{$ANIME}}}"
    const val OF_ANIME = "query(\$id:[Int!]){filterAnimeByExternalSite(site:ANILIST,id:\$id){$ANIME themes{$THEME}}}"
    const val INFO = "query(\$ids:[Int]){Page(perPage:50){media(id_in:\$ids,type:ANIME){id isAdult popularity coverImage{extraLarge large}}}}"

    private fun JsonObject.o(k: String) = this[k] as? JsonObject
    private fun JsonObject.list(k: String): List<JsonObject> = (this[k] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    private fun JsonObject.p(k: String) = this[k] as? JsonPrimitive
    private fun JsonObject.s(k: String) = p(k)?.contentOrNull?.trim().orEmpty()
    private fun JsonObject.i(k: String) = p(k)?.intOrNull ?: 0
    private fun JsonObject.yes(k: String) = p(k)?.booleanOrNull == true
    private fun https(u: String) = u.takeIf { it.startsWith("https://") }.orEmpty()

    fun input(s: RadioStation): JsonObject = buildJsonObject {
        put("spoiler", false)
        s.kind?.let { k -> put("type", buildJsonArray { add(JsonPrimitive(k.name)) }) }
        s.since?.let { put("yearGte", it) }; s.until?.let { put("yearLte", it) }
    }

    private fun song(t: JsonObject, a: JsonObject): RadioSong? {
        val kind = when (t.s("type").uppercase()) { "OP" -> ThemeKind.OP; "ED" -> ThemeKind.ED; else -> return null }
        val title = t.o("song")?.o("title")?.let { n -> n.s("romaji").ifEmpty { n.s("native") } }.orEmpty().ifEmpty { return null }
        // hanya rekaman yang tidak membocorkan cerita dan tidak ditandai dewasa
        val audio = t.list("entries").filterNot { it.yes("nsfw") || it.yes("spoiler") }.flatMap { it.o("videos")?.list("nodes").orEmpty() }
            .firstNotNullOfOrNull { v -> https(v.o("audio")?.s("link").orEmpty()).ifEmpty { null } } ?: return null
        val staff = t.o("song")?.list("staff").orEmpty()
        val artist = staff.filter { it.s("role").isEmpty() || it.s("role").startsWith("perform", true) }
            .map { it.s("alias").ifEmpty { it.o("artist")?.o("name")?.s("main").orEmpty() } }.filter { it.isNotEmpty() }.distinct().take(3).joinToString(", ")
        val name = a.o("title")?.s("romaji").orEmpty(); val en = a.o("title")?.s("english").orEmpty()
        val pics = a.list("imagesV2")
        val cover = listOf("LARGE_COVER", "SMALL_COVER").firstNotNullOfOrNull { f -> pics.firstOrNull { it.s("facet") == f }?.let { https(it.s("link")) }?.ifEmpty { null } }.orEmpty()
        return RadioSong(
            t.i("id"), kind, t.i("sequence").coerceAtLeast(1), title, artist, name.ifEmpty { en }, en.takeIf { !it.equals(name, true) }.orEmpty(), a.i("year"), audio, cover,
            a.list("resourcesV2").firstOrNull { it.s("site") == "ANILIST" }?.i("externalId") ?: 0, a.s("format").uppercase() == "TV",
        )
    }

    /** Jawaban [SHUFFLE]; null = bukan jawaban yang benar (layanannya bermasalah atau bentuknya berubah). */
    fun shuffled(root: JsonObject): List<RadioSong>? {
        val d = root.o("data") ?: return null
        if (d["themeShuffle"] !is JsonArray) return null
        return d.list("themeShuffle").mapNotNull { t -> t.o("anime")?.let { song(t, it) } }
    }

    /** Jawaban [OF_ANIME]; null = bukan jawaban yang benar. */
    fun ofAnime(root: JsonObject): List<RadioSong>? {
        val d = root.o("data") ?: return null
        if (d["filterAnimeByExternalSite"] !is JsonArray) return null
        return d.list("filterAnimeByExternalSite").flatMap { a -> a.list("themes").mapNotNull { song(it, a) } }
    }

    fun infos(root: JsonObject): Map<Int, RadioInfo> = root.o("data")?.o("Page")?.list("media").orEmpty().associate { m ->
        m.i("id") to RadioInfo(m.o("coverImage")?.let { c -> https(c.s("extraLarge")).ifEmpty { https(c.s("large")) } }.orEmpty(), m.i("popularity"), m.yes("isAdult"))
    }

    /**
     * Lengkapi [l] dengan keterangan AniList dan buang anime dewasa. [info] null = AniList tidak terjawab: yang dipakai hanya seri TV, karena
     * yang lain tidak bisa dipastikan aman.
     */
    fun known(l: List<RadioSong>, info: Map<Int, RadioInfo>?): List<RadioSong> =
        if (info == null) l.filter { it.tv }
        else l.mapNotNull { s -> info[s.ani]?.takeIf { !it.adult }?.let { i -> s.copy(cover = i.cover.ifEmpty { s.cover }, fame = i.fame) } }

    /** Lagu berikutnya dari [l]: belum diputar, satu per anime, dan dari anime yang dikenal dulu. Bila yang dikenal kurang, yang paling dikenal dari sisanya. */
    fun choose(l: List<RadioSong>, played: Set<Int>, want: Int = 12): List<RadioSong> {
        val fresh = l.filter { it.id !in played }.distinctBy { if (it.ani > 0) "${it.ani}" else it.anime }
        val good = fresh.filter { it.fame < 0 || it.fame >= KNOWN }
        return (if (good.size >= 5) good else good + fresh.filter { it !in good }.sortedByDescending { it.fame }.take(5 - good.size)).take(want)
    }

    /** Untukmu: paling banyak dua lagu per anime, diselang supaya anime yang sama tidak berurutan. */
    fun mixMine(l: List<RadioSong>, played: Set<Int>, want: Int = 12): List<RadioSong> {
        val by = l.filter { it.id !in played }.shuffled().groupBy { it.ani }.values.shuffled()
        return (by.mapNotNull { it.getOrNull(0) } + by.mapNotNull { it.getOrNull(1) }).take(want)
    }

    // ---- lagu yang disukai: disimpan di perangkat ----
    fun save(l: List<RadioSong>): String = buildJsonArray {
        for (s in l) add(buildJsonObject {
            put("id", s.id); put("k", s.kind.name); put("n", s.no); put("t", s.title); put("a", s.artist); put("j", s.anime); put("e", s.alt); put("y", s.year); put("u", s.audio); put("c", s.cover); put("ani", s.ani)
        })
    }.toString()

    fun load(e: JsonElement?): List<RadioSong> = (e as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { o ->
        val audio = https(o.s("u")); if (audio.isEmpty() || o.i("id") == 0) return@mapNotNull null
        RadioSong(o.i("id"), if (o.s("k") == "ED") ThemeKind.ED else ThemeKind.OP, o.i("n").coerceAtLeast(1), o.s("t"), o.s("a"), o.s("j"), o.s("e"), o.i("y"), audio, o.s("c"), o.i("ani"))
    }
}
