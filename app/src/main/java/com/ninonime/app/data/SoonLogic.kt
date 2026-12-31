package com.ninonime.app.data

import com.ninonime.app.data.source.TitleNorm
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/**
 * Anime yang belum tayang. [id] = nomor MyAnimeList (dipakai juga oleh Simpan dan tautan bagikan). Tanggalnya sering belum lengkap: [y], [m], [d] = 0 bila
 * belum diumumkan, dan [airAt] (ms) hanya ada bila jam tayang episode pertamanya sudah diketahui.
 */
data class SoonAnime(
    val id: Int, val title: String, val english: String = "", val native: String = "", val more: List<String> = emptyList(), val cover: String = "",
    val format: String = "", val eps: Int = 0, val minutes: Int = 0, val studios: List<String> = emptyList(), val genres: List<String> = emptyList(),
    val source: String = "", val season: String = "", val synopsis: String = "", val trailer: String = "",
    val y: Int = 0, val m: Int = 0, val d: Int = 0, val airAt: Long = 0, val fans: Int = 0,
)

/** Logika Segera Tayang (murni, uji SoonLogicTest): pembaca jawaban AniList dan Tenrai, tulisan tanggal, urutan, dan pencocokan dengan sumber streaming. */
object SoonLogic {
    val WIB: ZoneOffset = ZoneOffset.ofHours(7)
    private val YT = Regex("^[A-Za-z0-9_-]{11}$")

    private fun JsonObject.o(k: String) = this[k] as? JsonObject
    private fun JsonObject.a(k: String) = (this[k] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.trim().orEmpty()
    private fun JsonObject.i(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.intOrNull ?: 0
    private fun JsonObject.b(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull == true
    private fun JsonObject.names(k: String) = a(k).map { it.s("name") }.filter { it.isNotEmpty() }
    private fun https(u: String) = u.takeIf { it.startsWith("https://") }.orEmpty()

    /** Sinopsis tanpa tag HTML dan tanpa baris "(Source: ...)". */
    fun plain(raw: String): String = raw.replace(Regex("(?s)~!.*?!~"), "").replace(Regex("(?i)<br\\s*/?>"), "\n").replace(Regex("<[^>]{1,80}>"), "")
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#039;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
        .replace(Regex("(?is)[(\\[]\\s*(?:source|written by)\\b[^)\\]]{0,120}[)\\]]"), "").replace(Regex("[ \\t]+"), " ").replace(Regex("\\s*\\n\\s*"), "\n").trim()

    private val SEASON = mapOf("winter" to "Musim Dingin", "spring" to "Musim Semi", "summer" to "Musim Panas", "fall" to "Musim Gugur")
    private fun season(name: String, year: Int) = SEASON[name.lowercase()]?.let { if (year > 0) "$it $year" else "" }.orEmpty()
    private val SOURCE = mapOf(
        "original" to "Orisinal", "manga" to "Manga", "light novel" to "Light novel", "web novel" to "Web novel", "novel" to "Novel", "visual novel" to "Visual novel", "video game" to "Gim", "game" to "Gim",
        "web manga" to "Web manga", "one shot" to "One-shot", "four koma manga" to "Manga 4 panel", "4-koma manga" to "Manga 4 panel", "doujinshi" to "Doujinshi", "comic" to "Komik", "book" to "Buku", "card game" to "Gim kartu",
        "multimedia project" to "Proyek multimedia", "picture book" to "Buku bergambar", "live action" to "Live action", "music" to "Musik",
    )
    private fun source(raw: String) = SOURCE[raw.lowercase().replace('_', ' ')].orEmpty()
    private fun format(raw: String) = when (val f = raw.uppercase().replace('_', ' ')) { "", "UNKNOWN" -> ""; "MOVIE" -> "Movie"; "SPECIAL", "TV SPECIAL" -> "Special"; "TV SHORT" -> "TV Short"; "MUSIC" -> "Music"; else -> f }
    private fun adult(genres: List<String>) = genres.any { it.equals("Hentai", true) || it.equals("Erotica", true) }

    // ---- AniList
    /** Satu `media` AniList; null = tanpa nomor MyAnimeList, 18+, atau tanpa judul. */
    fun fromAniList(o: JsonObject): SoonAnime? {
        val id = o.i("idMal"); val t = o.o("title"); val romaji = t?.s("romaji").orEmpty(); val en = t?.s("english").orEmpty()
        val genres = (o["genres"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
        val title = romaji.ifEmpty { en }
        if (id !in 1 until 200_000_000 || title.isEmpty() || o.b("isAdult") || adult(genres)) return null
        val date = o.o("startDate"); val img = o.o("coverImage"); val tr = o.o("trailer")
        val next = o.o("nextAiringEpisode")?.takeIf { it.i("episode") == 1 }?.let { (it["airingAt"] as? JsonPrimitive)?.longOrNull } ?: 0L
        return SoonAnime(
            id, title, en.takeIf { !it.equals(title, true) }.orEmpty(), t?.s("native").orEmpty(),
            (o["synonyms"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.ifEmpty { null } }.orEmpty().take(8),
            https(img?.s("extraLarge").orEmpty()).ifEmpty { https(img?.s("large").orEmpty()) }, format(o.s("format")), o.i("episodes"), o.i("duration"),
            o.o("studios")?.names("nodes").orEmpty(), genres, source(o.s("source")), season(o.s("season"), o.i("seasonYear")), plain(o.s("description")),
            tr?.s("id")?.takeIf { tr.s("site").equals("youtube", true) && YT.matches(it) }.orEmpty(),
            date?.i("year") ?: 0, date?.i("month") ?: 0, date?.i("day") ?: 0, next * 1000, o.i("popularity"),
        )
    }

    /** Semua `media` di jawaban berisi beberapa `Page` (nama aliasnya bebas), tanpa dobel. */
    fun parseAniList(root: JsonObject): List<SoonAnime> =
        root.o("data")?.values?.mapNotNull { it as? JsonObject }?.flatMap { it.a("media") }?.mapNotNull(::fromAniList)?.distinctBy { it.id }.orEmpty()

    // ---- Tenrai (bentuk jawabannya sama dengan Jikan v4)
    fun fromTenrai(o: JsonObject): SoonAnime? {
        val id = o.i("mal_id"); val title = o.s("title").ifEmpty { o.s("title_english") }; val genres = o.names("genres") + o.names("themes") + o.names("demographics")
        if (id !in 1 until 200_000_000 || title.isEmpty() || adult(genres + o.names("explicit_genres")) || o.s("rating").startsWith("Rx", true)) return null
        val aired = o.o("aired"); val from = aired?.o("prop")?.o("from"); val iso = aired?.s("from").orEmpty(); val img = o.o("images"); val tr = o.o("trailer")
        val day = runCatching { LocalDate.parse(iso.take(10)) }.getOrNull()
        val en = o.s("title_english")
        // tanpa rincian prop, MyAnimeList menulis tanggal yang belum pasti sebagai "Oct 2027 to ?" dengan iso tanggal 1: jangan dianggap tanggal pasti
        val sure = from != null || Regex("^[A-Z][a-z]{2} \\d{1,2}, \\d{4}").containsMatchIn(aired?.s("string").orEmpty())
        return SoonAnime(
            id, title, en.takeIf { !it.equals(title, true) }.orEmpty(), o.s("title_japanese"), (o["title_synonyms"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty().take(8),
            https(img?.o("webp")?.s("large_image_url").orEmpty()).ifEmpty { https(img?.o("jpg")?.s("large_image_url").orEmpty()) }, format(o.s("type")), o.i("episodes"),
            Regex("(\\d+) min").find(o.s("duration"))?.groupValues?.get(1)?.toIntOrNull() ?: 0, o.names("studios"), genres.distinct(), source(o.s("source")), season(o.s("season"), o.i("year")),
            plain(o.s("synopsis")).removeSuffix("[Written by MAL Rewrite]").trim(), tr?.s("youtube_id")?.takeIf { YT.matches(it) }.orEmpty(),
            from?.i("year")?.takeIf { it > 0 } ?: day?.year ?: o.i("year"), from?.i("month") ?: (day?.monthValue ?: 0), if (from != null) from.i("day") else if (sure) day?.dayOfMonth ?: 0 else 0, 0L, o.i("members"),
        )
    }
    fun parseTenrai(root: JsonObject): List<SoonAnime> = root.a("data").mapNotNull(::fromTenrai).distinctBy { it.id }

    // ---- tanggal
    /** Hari tayang pertama (WIB); null = tanggalnya belum diumumkan. */
    fun day(s: SoonAnime): LocalDate? = if (s.airAt > 0) Instant.ofEpochMilli(s.airAt).atOffset(WIB).toLocalDate()
        else if (s.d > 0) runCatching { LocalDate.of(s.y, s.m, s.d) }.getOrNull() else null
    /** Hari terakhir yang masih mungkin menurut yang diumumkan (akhir bulan atau akhir tahun); null = tidak ada petunjuk sama sekali. */
    private fun latest(s: SoonAnime): LocalDate? = day(s) ?: when {
        s.y > 0 && s.m in 1..12 -> YearMonth.of(s.y, s.m).atEndOfMonth(); s.y > 0 -> LocalDate.of(s.y, 12, 31); else -> null
    }
    /** Tanggal tayangnya sudah tiba (hari ini ikut). */
    fun due(s: SoonAnime, now: Long): Boolean = if (s.airAt > 0) now >= s.airAt else day(s)?.let { !it.isAfter(today(now)) } ?: latest(s)?.isBefore(today(now)) ?: false
    fun today(now: Long): LocalDate = Instant.ofEpochMilli(now).atOffset(WIB).toLocalDate()

    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
    private fun month(n: Int) = MONTHS[n - 1]
    /** "05 Jan 2027 · 22:30 WIB", "05 Jan 2027", "Jan 2027", "Musim Dingin 2027", "2027", atau "Belum diumumkan". */
    fun dateText(s: SoonAnime): String {
        val d = day(s)
        return when {
            d != null -> "%02d %s %d".format(d.dayOfMonth, month(d.monthValue), d.year) + if (s.airAt > 0) " · " + Instant.ofEpochMilli(s.airAt).atOffset(WIB).let { "%02d:%02d WIB".format(it.hour, it.minute) } else ""
            s.y > 0 && s.m in 1..12 -> "${month(s.m)} ${s.y}"
            s.season.isNotEmpty() -> s.season
            s.y > 0 -> "${s.y}"
            else -> "Belum diumumkan"
        }
    }
    /** Kepala kartu Beranda: "5 Jan", "Mar 2027", "2027", atau "Segera". */
    fun shortDate(s: SoonAnime, now: Long): String {
        val d = day(s)
        return when {
            d != null -> "${d.dayOfMonth} ${month(d.monthValue)}" + if (d.year != today(now).year && ChronoUnit.DAYS.between(today(now), d) > 180) " ${d.year}" else ""
            s.y > 0 && s.m in 1..12 -> "${month(s.m)} ${s.y}"
            s.y > 0 -> "${s.y}"
            else -> "Segera"
        }
    }
    /** "Hari ini", "Besok", "12 hari lagi", "3 bulan lagi", "Menunggu rilis"; kosong bila tanggalnya belum pasti. */
    fun countdown(s: SoonAnime, now: Long): String {
        if (due(s, now) && day(s) != today(now)) return "Menunggu rilis"
        val n = ChronoUnit.DAYS.between(today(now), day(s) ?: return "")
        return when { n == 0L -> "Hari ini"; n == 1L -> "Besok"; n < 60 -> "$n hari lagi"; else -> "${n / 30} bulan lagi" }
    }

    /** Waktu pengingat (ms): jam tayangnya, digeser ke 08.00–22.00 WIB; tanpa jam = 09.00. null = tanggalnya belum ada atau sudah lewat. */
    fun remindAt(s: SoonAnime, now: Long): Long? {
        val d = day(s) ?: return null
        val at = if (s.airAt <= 0) d.atTime(9, 0) else Instant.ofEpochMilli(s.airAt).atOffset(WIB).toLocalDateTime().let {
            if (it.hour < 8) it.toLocalDate().atTime(8, 0) else if (it.toLocalTime() > LocalTime.of(22, 0)) it.toLocalDate().plusDays(1).atTime(8, 0) else it
        }
        return at.toInstant(WIB).toEpochMilli().takeIf { it > now }
    }

    /** Yang bertanggal dulu (terdekat di depan), lalu yang belum bertanggal menurut banyaknya penggemar. Yang lewat lebih dari 45 hari dianggap tertunda dan ditaruh di belakang. */
    fun order(l: List<SoonAnime>, now: Long): List<SoonAnime> {
        val t = today(now)
        fun late(s: SoonAnime) = latest(s)?.let { ChronoUnit.DAYS.between(it, t) > 45 } == true
        val (dated, rest) = l.distinctBy { it.id }.partition { it.y > 0 && it.m > 0 && !late(it) }
        return dated.sortedWith(compareBy<SoonAnime> { latest(it) }.thenByDescending { it.fans }) + rest.sortedWith(compareBy<SoonAnime> { late(it) }.thenByDescending { it.fans })
    }

    // ---- pencocokan dengan sumber streaming
    /** Judul yang boleh cocok, dari yang paling mungkin dipakai sumber Indonesia (romaji). Untuk musim ke-2 dan seterusnya, nama lain yang tidak menyebut musimnya dibuang: itu juga nama musim pertamanya. */
    fun wants(s: SoonAnime): List<String> {
        fun season(t: String) = Regex("\\|s\\d+").find(TitleNorm.key(AnimeExtrasLogic.canon(t)))?.value.orEmpty()
        val want = season(s.title).ifEmpty { season(s.english) }
        return (listOf(s.title, s.english) + s.more + s.native).filter { TitleNorm.key(it).isNotEmpty() && (want.isEmpty() || season(it) == want) }.distinctBy { TitleNorm.key(it) }
    }

    /**
     * Judul yang namanya sama bisa saja versi lama (remake) atau musim lain. Diterima hanya bila tahunnya cocok, dan jumlah episodenya masuk akal
     * untuk anime yang baru mulai: paling banyak 13 lebih dari jumlah minggunya (rilis borongan), atau 3 bila tanggal tayangnya belum tiba.
     */
    fun plausible(s: SoonAnime, year: Int?, episodes: Int, now: Long): Boolean {
        if (episodes <= 0) return false
        val aired = due(s, now)
        if (year != null && year > 0) { if (s.y > 0 && year < s.y - 1) return false } else if (!aired) return false
        val first = day(s) ?: latest(s)
        val weeks = first?.let { ChronoUnit.DAYS.between(it, today(now)) / 7 } ?: 0
        return episodes <= if (!aired) 3 else (weeks.coerceAtLeast(0) + 14).toInt()
    }

    // ---- simpanan di HP
    fun encode(l: List<SoonAnime>) = buildJsonArray { l.forEach { add(toJson(it)) } }.toString()
    fun toJson(s: SoonAnime) = buildJsonObject {
        fun list(k: String, v: List<String>) = put(k, buildJsonArray { v.forEach { add(it) } })
        put("id", s.id); put("t", s.title); put("e", s.english); put("n", s.native); list("w", s.more); put("c", s.cover); put("f", s.format); put("ep", s.eps); put("mi", s.minutes)
        list("st", s.studios); list("g", s.genres); put("so", s.source); put("se", s.season); put("sy", s.synopsis.take(4000)); put("tr", s.trailer); put("y", s.y); put("m", s.m); put("d", s.d); put("at", s.airAt); put("p", s.fans)
    }
    fun fromJson(o: JsonObject): SoonAnime? {
        fun list(k: String) = (o[k] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
        val id = o.i("id").takeIf { it > 0 } ?: return null
        return SoonAnime(
            id, o.s("t"), o.s("e"), o.s("n"), list("w"), https(o.s("c")), o.s("f"), o.i("ep"), o.i("mi"), list("st"), list("g"), o.s("so"), o.s("se"), o.s("sy"),
            o.s("tr").takeIf { YT.matches(it) }.orEmpty(), o.i("y"), o.i("m"), o.i("d"), (o["at"] as? JsonPrimitive)?.longOrNull ?: 0L, o.i("p"),
        )
    }
}
