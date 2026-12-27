package com.ninonime.app.data.source.tap2play

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Pengurai murni Tap2Play (HTML/JSON → model ringan, tanpa jaringan & tanpa API Android; diuji di jvm-tests).
 *
 * Struktur situs yang diurai (per 2026-12):
 *  - Kartu katalog: `a.card[href^=/movie/|/tv/]` berisi `div.card-info h3` (judul), `span.text-zinc-500` (tahun),
 *    pill jenis (`Movie` ungu / `TV` biru), dan `div.card-img img` (poster TMDB).
 *  - Paginasi: teks `Page N of M` + tautan `Next`.
 *  - Pencarian JSON `/api/search`: `results[]{id, media_type, title, release_date, poster_path, vote_average}`.
 *  - Detail: JSON-LD (`@type` `Movie`/`TVSeries`; ada di akar atau di dalam `@graph`), blok info
 *    `p > span.text-zinc-500` (Released/Duration/Genre/Country/Director/Writer/Creator/Production), sinopsis
 *    `p.line-clamp-3`, rating teks `IMDB: 6.6`, kartu season `a.card[href^=/watch/tv/{id}/]`.
 *  - Halaman tonton: `iframe#playerFrame` (`srcdoc` berisi form GET `/api/go` dengan input tersembunyi
 *    `t,id,x,bd,s,e`, atau `src` langsung), `var SRV_MAP={...}` + `SRV_DEF="..."`, dropdown season
 *    `<option value="N">Season N (M eps)</option>`, kartu episode `a.episode-btn` (`.ep-num`, judul, tanggal · ★ skor).
 *  - Halaman "Quick check" (tandingan bot) hanya berisi `<title>Quick check</title>` tanpa pemutar.
 *  - Genre `a.genre-card[href^=/genre/{slug}]`.
 *  - KeepFast: iframe `#pf[data-api]`; Stella: `window.__LSV=[...]` ([0] varian magnet, [1] kunci edge per hash);
 *    edge: `{"u":["…master.m3u8…"]}`.
 *  - Vip: iframe `#player_iframe[data-api]` (`/vs_src.php`) → Stella `window.CFG` (`playerUrl`) → pemutar
 *    `window.CONFIG` (`api` film / `streamBase` seri + `apiToken`) → API `&stream_urls` → `cast_urls` + `gen_token`
 *    → `generate.php` → playlist `/pli/<P>/master.m3u8?token=` (token juga tertanam di varian & segmen).
 *  - VidAPI: iframe `#pf[data-api]` (`/embed/va_src.php`) → Stella-va `const CONFIG` (`streamDataApiUrl` +
 *    `apiToken` + `mediaType`/`mediaId`) → API sama seperti Vip (host data beda).
 */
object Tap2PlayParser {
    const val PREFIX = "tp"

    private val JSON = Json { ignoreUnknownKeys = true; isLenient = true }
    private val ID_HREF = Regex("""/(movie|tv)/(\d+)""")
    private val YEAR_RE = Regex("""(?:19|20)\d{2}""")
    private val RES_RE = Regex("""\d{3,4}""")
    private val PAGE_OF = Regex("""Page\s+(\d+)\s+of\s+(\d+)""")
    private val SRV_DEF_RE = Regex("""SRV_DEF\s*=\s*"([^"]+)"""")
    private val BTIH_RE = Regex("""btih:([A-Za-z0-9]+)""")
    private val IMDB_RE = Regex("""IMDB:\s*([\d.]+)""")
    private val QUICK_CHECK_RE = Regex("""<title>[^<]*Quick check""", RegexOption.IGNORE_CASE)
    private val WATCH_TITLE_RE = Regex("""<title>Watch\s+(.+?)\s*[-·]?\s*(?:S\d+\s*E\d+)?\s*\|""")
    private val SEASON_RE = Regex("""^Season\s+(\d+)$""", RegexOption.IGNORE_CASE)
    private val EP_HREF = Regex("""/watch/tv/\d+/\d+/(\d+)""")
    private val AIRED_RE = Regex("""([A-Za-z]{3})\s+(\d{1,2}),\s*((?:19|20)\d{2})""")
    private val TMDB_SIZE = Regex("""(image\.tmdb\.org/t/p/)(w\d+|original)/""", RegexOption.IGNORE_CASE)
    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    // ------------------------------------------------------------------------------------------------ kunci

    /** Kunci judul film/seri: `tp|movie|{id}` / `tp|tv|{id}`. */
    fun keyOf(movie: Boolean, id: String): String = "$PREFIX|${if (movie) "movie" else "tv"}|${id.trim()}"

    /** Kunci episode seri: `tp|tv|{id}|{season}|{no}` (film memakai kunci judulnya). */
    fun epKeyOf(id: String, season: Int, no: Int): String = "$PREFIX|tv|${id.trim()}|$season|$no"

    data class ParsedKey(val movie: Boolean, val id: String, val season: Int, val no: Int)

    /** Uraikan kunci `tp|…`; null bila bentuknya bukan kunci Tap2Play. */
    fun parseKey(key: String): ParsedKey? {
        val p = key.trim().split('|')
        if (p.getOrNull(0) != PREFIX) return null
        val movie = p.getOrNull(1) == "movie"
        if (!movie && p.getOrNull(1) != "tv") return null
        val id = p.getOrNull(2)?.trim()?.takeIf { it.toIntOrNull() != null } ?: return null
        return ParsedKey(movie, id, p.getOrNull(3)?.toIntOrNull() ?: 0, p.getOrNull(4)?.toIntOrNull() ?: 0)
    }

    // ------------------------------------------------------------------------------------------------ model

    /** Kartu katalog/pencarian. [key] kunci judul lengkap (`tp|…`). */
    data class Card(val key: String, val title: String, val cover: String, val year: Int?, val movie: Boolean, val score: Double? = null)

    /** Satu episode daftar tonton. [aired] ISO ("2008-01-20") atau kosong. */
    data class Ep(val no: Int, val title: String, val aired: String)

    /** Metadata satu judul dari halaman detail. [seasons] nomor season serinya (film: kosong), [related] "You may also like". */
    data class Detail(
        val card: Card, val backdrop: String, val genres: List<String>, val countries: List<String>,
        val synopsis: String, val duration: String, val seasons: List<Int>, val related: List<Card>,
    )

    /** Form tersembunyi di `srcdoc` iframe (`/api/go`): jenis, id, season, episode. */
    data class Form(val kind: String, val id: String, val season: Int, val no: Int)

    /** Halaman tonton: form pemutar, peta server embed (dan bawaannya), serta daftar episode season ini. */
    data class Watch(val title: String, val episodes: List<Ep>, val form: Form?, val srvMap: Map<String, String>, val srvDef: String)

    /** Satu berkas KeepFast di edge: hash magnet dan kuncinya (kosong = tanpa kunci). */
    data class EdgeRef(val hash: String, val key: String)

    /** Balasan API `data-api`: `src` = halaman pemutar Stella, `error` = "busy"/"maintenance"/… */
    data class Kf(val src: String, val error: String)

    /** Konfigurasi pemutar Vip (halaman Stella): API stream film, API dasar seri, token API sekali pakai. */
    data class VsConfig(val api: String, val streamBase: String, val apiToken: String)

    /** Konfigurasi pemutar VidAPI (vidapi.ru): API data sendiri + token + media yang dimainkan. */
    data class VaConfig(val apiUrl: String, val apiToken: String, val id: String, val movie: Boolean)

    /** Balasan `&stream_urls`: playlist ber-token (`cast_urls`) + token host (`gen_token`). */
    data class StreamResp(val casts: List<String>, val genToken: String)

    /** Kartu genre dari halaman jelajahnya. */
    data class Tag(val slug: String, val name: String)

    // ------------------------------------------------------------------------------------------------ kartu & daftar

    /** Semua kartu katalog (`a.card`) di [html]; kartu tanpa tautan id/judul dilewati. */
    fun cards(html: String, baseUrl: String): List<Card> = cards(Jsoup.parse(html, baseUrl))

    private fun cards(doc: Document): List<Card> = doc.select("a.card").mapNotNull(::card).distinctBy { it.key }

    private fun card(a: Element): Card? {
        val m = ID_HREF.find(a.attr("href")) ?: return null
        val movie = m.groupValues[1] == "movie"
        val title = textOf(a.selectFirst("div.card-info h3")) ?: a.attr("title").trim().ifEmpty { return null }
        val cover = imgOf(a.selectFirst("div.card-img img"))
        val year = a.select("div.card-info span.text-zinc-500").firstNotNullOfOrNull { yearOf(it.text()) }
        return Card(keyOf(movie, m.groupValues[2]), title, cover, year, movie)
    }

    /** true bila masih ada halaman berikutnya (`Page N of M` dengan N < M, atau tautan `Next`). */
    fun nextPage(html: String): Boolean {
        val m = PAGE_OF.find(html)
        if (m != null) return (m.groupValues[2].toIntOrNull() ?: 0) > (m.groupValues[1].toIntOrNull() ?: 1)
        return Jsoup.parse(html).select("a").any { it.text().equals("Next", true) }
    }

    /** Hasil `/api/search` (JSON): `results[]{id, media_type, title|name, release_date|first_air_date, poster_path, vote_average}`. */
    fun search(jsonText: String): List<Card> =
        parseObj(jsonText)?.arr("results").orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = o.str("id")?.takeIf { it.toIntOrNull() != null } ?: return@mapNotNull null
            val title = (o.str("title") ?: o.str("name"))?.trim().orEmpty().ifEmpty { return@mapNotNull null }
            val movie = !o.str("media_type").equals("tv", true)
            val date = o.str("release_date") ?: o.str("first_air_date")
            Card(keyOf(movie, id), title, posterOf(o.str("poster_path")), yearOf(date.orEmpty()), movie, o.dbl("vote_average"))
        }.distinctBy { it.key }

    /** Kartu genre (`a.genre-card`): slug dari `/genre/{slug}`, nama dari `h3`. */
    fun genreTags(html: String, baseUrl: String): List<Tag> =
        Jsoup.parse(html, baseUrl).select("a.genre-card").mapNotNull { a ->
            val path = a.attr("href").substringBefore('?').trim('/')
            if (!path.startsWith("genre/")) return@mapNotNull null
            Tag(path.removePrefix("genre/").trim('/'), textOf(a.selectFirst("h3")) ?: return@mapNotNull null)
        }.distinctBy { it.slug }

    // ------------------------------------------------------------------------------------------------ detail

    /**
     * Metadata satu judul dari halaman detail `/movie/{id}` atau `/tv/{id}`. Sumber utama JSON-LD
     * (`@type` Movie/TVSeries), dilengkapi blok info `Label:`/`Value`. null bila halaman bukan detail.
     */
    fun detail(html: String, baseUrl: String, key: String): Detail? {
        val parsed = parseKey(key) ?: return null
        val doc = Jsoup.parse(html, baseUrl)
        val ld = jsonLd(doc, if (parsed.movie) "Movie" else "TVSeries") ?: return null
        val h1 = doc.selectFirst("h1")?.text().orEmpty()
        val title = (ld.str("name") ?: h1).trim().ifEmpty { return null }

        val info = infoBlocks(doc)
        val year = yearOf(ld.str("datePublished").orEmpty()) ?: yearOf(info["Released"].orEmpty()) ?: yearOf(h1)
        val score = ld.obj("aggregateRating")?.dbl("ratingValue")
            ?: IMDB_RE.find(doc.text())?.groupValues?.get(1)?.toDoubleOrNull()
        val ogImage = doc.selectFirst("meta[property='og:image']")?.attr("content")?.trim().orEmpty()
        val poster = imgUp(ogImage.ifBlank { imgOf(doc.selectFirst("div.card-img img, figure img")) }, "w500")
        return Detail(
            card = Card(key, title, poster, year, parsed.movie, score), backdrop = imgUp(poster, "w1280"),
            genres = (ld.strings("genre").map { it.trim() }.filter { it.isNotEmpty() } + csv(info["Genre"])).distinct(),
            countries = csv(info["Country"]), synopsis = textOf(doc.selectFirst("p.line-clamp-3")).orEmpty(),
            duration = info["Duration"].orEmpty(),
            seasons = seasonNumbers(doc, parsed.id).ifEmpty { (1..(ld.int("numberOfSeasons") ?: 0)).toList() },
            related = cards(doc).filter { it.key != key },
        )
    }

    private fun csv(raw: String?): List<String> = raw.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }

    /** Nomor season dari kartu season detail (`a.card[href^=/watch/tv/{id}/{n}/…]`, judul "Season N"). */
    private fun seasonNumbers(doc: Document, id: String): List<Int> {
        val href = Regex("""/watch/tv/$id/(\d+)/\d+""")
        return doc.select("a.card[href]").mapNotNull { a ->
            val m = href.find(a.attr("href")) ?: SEASON_RE.find(a.selectFirst("h3")?.text().orEmpty())
            m?.groupValues?.get(1)?.toIntOrNull()
        }.filter { it > 0 }.distinct().sorted()
    }

    /** Blok info detail: pasangan `Label:` → nilai (Released, Duration, Genre, Country, …). */
    private fun infoBlocks(doc: Document): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (p in doc.select("p")) {
            val label = p.selectFirst("span.text-zinc-500")?.text()?.trim()?.trimEnd(':') ?: continue
            if (label.isEmpty()) continue
            // nilai ada di span di sebelahnya: teks penuh "Label: nilai" → buang awalan labelnya
            val value = p.text().trim().removePrefix("$label:").trim()
            if (value.isNotEmpty()) out.putIfAbsent(label, value)
        }
        return out
    }

    /** Cari blok JSON-LD bertipe [type]: akar dokumen atau elemen di dalam `@graph`. */
    private fun jsonLd(doc: Document, type: String): JsonObject? {
        for (s in doc.select("script[type=application/ld+json]")) {
            val root = parseObj(s.data()) ?: continue
            (listOf(root) + root.arr("@graph").orEmpty()).filterIsInstance<JsonObject>()
                .firstOrNull { it.str("@type")?.contains(type, true) == true }?.let { return it }
        }
        return null
    }

    // ------------------------------------------------------------------------------------------------ halaman tonton

    /** true bila halaman adalah tandingan "Quick check" (tanpa pemutar). */
    fun isQuickCheck(html: String): Boolean = QUICK_CHECK_RE.containsMatchIn(html)

    /**
     * Uraikan halaman tonton `/watch/movie/{id}` atau `/watch/tv/{id}/{s}/{e}`: form pemutar di `srcdoc` iframe,
     * `SRV_MAP`/`SRV_DEF`, dan daftar episode season ini. null = Quick check / bukan halaman tonton.
     */
    fun watch(html: String, baseUrl: String): Watch? {
        if (isQuickCheck(html)) return null
        val doc = Jsoup.parse(html, baseUrl)
        val frame = doc.selectFirst("iframe#playerFrame") ?: return null
        val title = doc.selectFirst("h1")?.ownText()?.trim()?.takeIf { it.isNotEmpty() }
            ?: WATCH_TITLE_RE.find(html)?.groupValues?.get(1)?.trim() ?: return null
        val episodes = doc.select("a.episode-btn").mapNotNull { a ->
            val m = EP_HREF.find(a.attr("href")) ?: return@mapNotNull null
            val no = a.selectFirst(".ep-num")?.text()?.trim()?.trimStart('#')?.toIntOrNull()
                ?: m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            // baris terakhir: "Jan 20, 2008 · ★ 8.5"
            val date = a.select("p").lastOrNull()?.text().orEmpty().split('·').firstOrNull { part -> MONTHS.any { it in part } }
            Ep(no, textOf(a.selectFirst("p")).orEmpty(), date?.let(::airedIso).orEmpty())
        }.distinctBy { it.no }
        val (srvMap, srvDef) = srvMapOf(html)
        return Watch(title, episodes, formOf(frame.attr("srcdoc")), srvMap, srvDef)
    }

    /** Form GET `/api/go` di dalam `srcdoc`: input tersembunyi `t,id,s,e`. */
    private fun formOf(srcdoc: String): Form? {
        val f = Jsoup.parse(srcdoc).selectFirst("form") ?: return null
        fun v(name: String) = f.selectFirst("input[name=$name]")?.attr("value")?.trim().orEmpty()
        val id = v("id").ifEmpty { return null }
        return Form(v("t"), id, v("s").toIntOrNull() ?: 0, v("e").toIntOrNull() ?: 0)
    }

    /** `var SRV_MAP={…}` + `SRV_DEF="…"`. Peta kosong bila halaman tidak memakainya. */
    fun srvMapOf(html: String): Pair<Map<String, String>, String> {
        val obj = jsonAfter(html, "SRV_MAP=") as? JsonObject
        val map = obj.orEmpty().mapValues { (_, v) -> (v as? JsonPrimitive)?.contentOrNull.orEmpty() }.filterValues { it.isNotBlank() }
        val def = SRV_DEF_RE.find(html)?.groupValues?.get(1)?.trim().orEmpty().ifEmpty { "keepfast" }
        return map to def
    }

    /** `data-api` elemen pemutar embed apa pun (KeepFast/VidAPI `iframe#pf`, Vip `iframe#player_iframe`); `&amp;` dibetulkan. */
    fun embedDataApi(html: String): String? =
        Jsoup.parse(html).select("[data-api]").map { it.attr("data-api").replace("&amp;", "&").trim() }.firstOrNull { it.isNotEmpty() }

    /** `window.CFG` halaman Stella Vip → `playerUrl` (alamat halaman pemutarnya; bisa relatif). */
    fun vsCfg(html: String): String? = (jsonAfter(html, "window.CFG =") as? JsonObject)?.str("playerUrl")?.takeIf { it.isNotBlank() }

    /** `window.CONFIG` halaman pemutar Vip: `api` (film, sudah memuat `&stream_urls`), `streamBase` (seri), `apiToken`. */
    fun vsConfig(html: String): VsConfig? {
        val o = jsonAfter(html, "window.CONFIG =") as? JsonObject ?: return null
        val tok = o.str("apiToken")?.takeIf { it.isNotBlank() } ?: return null
        val api = o.str("api").orEmpty()
        val base = o.str("streamBase").orEmpty()
        if (api.isBlank() && base.isBlank()) return null
        return VsConfig(api, base, tok)
    }

    /** `const CONFIG = {…}` halaman pemutar VidAPI: `streamDataApiUrl` + `apiToken` + media (film/seri). */
    fun vaConfig(html: String): VaConfig? {
        val o = jsonAfter(html, "const CONFIG =") as? JsonObject ?: return null
        val url = o.str("streamDataApiUrl")?.takeIf { it.startsWith("http", true) } ?: return null
        val tok = o.str("apiToken")?.takeIf { it.isNotBlank() } ?: return null
        val id = o.str("mediaId")?.takeIf { it.isNotBlank() } ?: return null
        return VaConfig(url, tok, id, o.str("mediaType") != "tv")
    }

    /** Balasan `&stream_urls`: `cast_urls` (playlist `/plac/`) + `gen_token` (token host playlist). */
    fun streamResp(jsonText: String): StreamResp {
        val o = parseObj(jsonText)
        val casts = o?.obj("data")?.strings("cast_urls").orEmpty().filter { it.startsWith("http", true) }
        val genToken = (o?.get("gen_token") as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()   // bisa juga `false`
        return StreamResp(casts, genToken)
    }

    /** Master HLS ber-token di body (varian iOS `/pli/`) dari playlist Chromecast `/plac/<P>/master.m3u8`. null bila bentuk lain. */
    fun pliMaster(castUrl: String, token: String): String? {
        val host = castUrl.substringBefore("/plac/", "")
        val id = castUrl.substringAfter("/plac/", "").substringBefore('/')
        return if (host.isEmpty() || id.isBlank() || token.isBlank()) null else "$host/pli/$id/master.m3u8?token=$token"
    }

    /** Urutan server Direct: Vip (utama) → KeepFast → VidAPI; kunci yang tidak ada di peta dilewati. */
    fun directServers(srvMap: Map<String, String>): List<String> =
        listOf("vip", "keepfast", "vidapiru").filter { srvMap.containsKey(it) }

    /** Paling banyak server web yang ditawarkan saat semua Direct gagal. */
    private const val MAX_EMBEDS = 3

    /** Server web cadangan: Vip dan KeepFast dulu, lalu bawaan situs ([srvDef]), lalu urutan situs; paling banyak [MAX_EMBEDS]. */
    fun embedServers(srvMap: Map<String, String>, srvDef: String): List<String> =
        (listOf("vip", "keepfast", srvDef) + srvMap.keys).distinct().filter { srvMap.containsKey(it) }.take(MAX_EMBEDS)

    // ------------------------------------------------------------------------------------------------ KeepFast → Stella → edge

    /**
     * Berkas di `window.__LSV=[...]` menurut urutan dicoba: 1080p ke bawah dari yang tertinggi, lalu di atas 1080p, lalu yang tidak
     * menyebut resolusinya. Urutan situs tidak bisa dipakai: 720p sering ditulis sebelum 1080p. Kosong bila tidak ada.
     */
    fun edgeRefs(html: String): List<EdgeRef> {
        val lsv = jsonAfter(html, "__LSV=", '[') as? JsonArray ?: return emptyList()
        val files = (lsv.getOrNull(1) as? JsonObject).orEmpty()
            .mapNotNull { (hash, v) -> (v as? JsonObject)?.let { hash to it.str("k").orEmpty() } }.toMap()
        return (lsv.getOrNull(0) as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
            .sortedBy { v -> val r = resOf(v); if (r == 0) Int.MAX_VALUE else if (r <= 1080) 1080 - r else r }
            .mapNotNull { v -> BTIH_RE.find(v.str("m").orEmpty())?.groupValues?.get(1) }
            .map { hash -> EdgeRef(hash, files[hash] ?: files.values.firstOrNull().orEmpty()) }
    }

    private fun resOf(v: JsonObject): Int = listOfNotNull(v.str("q"), v.str("label")).firstNotNullOfOrNull { s ->
        if (s.contains("4k", true)) 2160 else RES_RE.find(s)?.value?.toInt()
    } ?: 0

    /** Alamat edge lightserv: `<origin>/lightserv/edge?h={hash}&p={kunci}`. */
    fun edgeUrl(origin: String, ref: EdgeRef): String =
        "$origin/lightserv/edge?h=${ref.hash}" + if (ref.key.isBlank()) "" else "&p=${ref.key}"

    /** Balasan edge: daftar URL master (`{"u":[...]}`). */
    fun edge(jsonText: String): List<String> =
        parseObj(jsonText)?.strings("u").orEmpty().filter { it.startsWith("http", true) }

    /** Balasan API KeepFast: `{"src":…}` / `{"error":"busy"}`. */
    fun kf(jsonText: String): Kf {
        val o = parseObj(jsonText)
        return Kf(o?.str("src").orEmpty(), o?.str("error").orEmpty())
    }

    // ------------------------------------------------------------------------------------------------ bantuan

    private fun parseObj(raw: String): JsonObject? = runCatching { JSON.parseToJsonElement(raw) as? JsonObject }.getOrNull()

    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.int(k: String): Int? = str(k)?.toIntOrNull()
    private fun JsonObject.dbl(k: String): Double? = str(k)?.toDoubleOrNull()
    private fun JsonObject.arr(k: String): JsonArray? = this[k] as? JsonArray
    private fun JsonObject.obj(k: String): JsonObject? = this[k] as? JsonObject
    private fun JsonObject.strings(k: String): List<String> = arr(k).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

    /** Teks elemen; null bila tidak ada atau kosong. */
    private fun textOf(el: Element?): String? = el?.text()?.trim()?.takeIf { it.isNotEmpty() }

    private fun imgOf(img: Element?): String {
        img ?: return ""
        return img.absUrl("src").ifBlank { img.attr("src") }.ifBlank { img.attr("data-src") }.trim()
    }

    /** Poster TMDB dari `poster_path` (`/abc.jpg` → `…/w342/abc.jpg`). */
    private fun posterOf(path: String?): String {
        if (path.isNullOrBlank()) return ""
        return if (path.startsWith("http", true)) path else "https://image.tmdb.org/t/p/w342$path"
    }

    /** Naikkan ukuran gambar TMDB (`w342` → [size]); URL lain kembali apa adanya. */
    private fun imgUp(url: String, size: String): String = TMDB_SIZE.replace(url) { "${it.groupValues[1]}$size/" }

    private fun yearOf(raw: String): Int? = YEAR_RE.find(raw)?.value?.toIntOrNull()

    /** "Jan 20, 2008" → "2008-01-20"; bentuk lain dikembalikan apa adanya (dipotong 10 karakter bila sudah ISO). */
    private fun airedIso(raw: String): String {
        val t = raw.trim()
        val (mon, day, year) = AIRED_RE.find(t)?.destructured ?: return t.take(10)
        val mo = MONTHS.indexOf(mon) + 1
        return if (mo == 0) t.take(10) else "$year-${"$mo".padStart(2, '0')}-${day.padStart(2, '0')}"
    }

    /** JSON berimbang yang dimulai [open] setelah [marker] (peka tanda kutip & lambang balik). */
    private fun jsonAfter(html: String, marker: String, open: Char = '{'): JsonElement? {
        val i = html.indexOf(marker)
        val start = if (i < 0) -1 else html.indexOf(open, i)
        if (start < 0) return null
        val close = if (open == '{') '}' else ']'
        var depth = 0
        var inStr = false
        var esc = false
        for (j in start until html.length) {
            val c = html[j]
            when {
                esc -> esc = false
                inStr && c == '\\' -> esc = true
                c == '"' -> inStr = !inStr
                inStr -> Unit
                c == open -> depth++
                c == close -> if (--depth == 0) return runCatching { JSON.parseToJsonElement(html.substring(start, j + 1)) }.getOrNull()
            }
        }
        return null
    }
}
