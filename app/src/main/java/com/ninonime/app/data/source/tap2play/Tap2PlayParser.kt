package com.ninonime.app.data.source.tap2play

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element


/**
 * Pengurai murni Tap2Play (HTML/JSON → model ringan, tanpa jaringan & tanpa API Android; diuji di jvm-tests).
 *
 * Struktur situs yang diurai (per 2026-12):
 *  - Kartu katalog: `a.card[href^=/movie/|/tv/]` berisi `div.card-info h3` (judul), `span.text-zinc-500` (tahun),
 *    pill jenis (`Movie` ungu / `TV` biru), dan `div.card-img img` (poster TMDB).
 *  - Top 10 beranda: `div.top10-card > span.top10-rank + a.card[title]`.
 *  - Paginasi: teks `Page N of M` + tautan `Next`.
 *  - Pencarian JSON `/api/search`: `results[]{id, media_type, title, release_date, poster_path, vote_average}`.
 *  - Detail: JSON-LD (`@type` `Movie`/`TVSeries`; ada di akar atau di dalam `@graph`), blok info
 *    `p > span.text-zinc-500` (Released/Duration/Genre/Country/Director/Writer/Creator/Production), sinopsis
 *    `p.line-clamp-3`, rating teks `IMDB: 6.6`, kartu season `a.card[href^=/watch/tv/{id}/]`.
 *  - Halaman tonton: `iframe#playerFrame` (`srcdoc` berisi form GET `/api/go` dengan input tersembunyi
 *    `t,id,x,bd,s,e`, atau `src` langsung), `var SRV_MAP={...}` + `SRV_DEF="..."`, dropdown season
 *    `<option value="N">Season N (M eps)</option>`, kartu episode `a.episode-btn` (`.ep-num`, judul, tanggal · ★ skor).
 *  - Halaman "Quick check" (tandingan bot) hanya berisi `<title>Quick check</title>` tanpa pemutar.
 *  - Genre `a.genre-card[href^=/genre/{slug}]`, negara `a.network-card[href^=/country/{iso}]`.
 *  - KeepFast: iframe `#pf[data-api]`; Stella: `window.__LSV=[...]` (varian magnet, berkas per-hash, subtitle, bahasa);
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
    private val M3U8_RE = Regex("""https?://[^"'\s<>\\]+\.m3u8(?:\?[^"'\s<>\\]*)?""", RegexOption.IGNORE_CASE)
    private val MP4_RE = Regex("""https?://[^"'\s<>\\]+\.mp4(?:\?[^"'\s<>\\]*)?""", RegexOption.IGNORE_CASE)
    private val PAGE_OF = Regex("""Page\s+(\d+)\s+of\s+(\d+)""")
    private val SRV_DEF_RE = Regex("""SRV_DEF\s*=\s*"([^"]+)"""")
    private val BTIH_RE = Regex("""btih:([A-Za-z0-9]+)""")
    private val MONTHS = mapOf(
        "Jan" to "01", "Feb" to "02", "Mar" to "03", "Apr" to "04", "May" to "05", "Jun" to "06",
        "Jul" to "07", "Aug" to "08", "Sep" to "09", "Oct" to "10", "Nov" to "11", "Dec" to "12",
    )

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
        val movie = when (p.getOrNull(1)) {
            "movie" -> true
            "tv" -> false
            else -> return null
        }
        val id = p.getOrNull(2)?.trim().orEmpty()
        if (id.isBlank() || id.toIntOrNull() == null) return null
        return ParsedKey(movie, id, p.getOrNull(3)?.toIntOrNull() ?: 0, p.getOrNull(4)?.toIntOrNull() ?: 0)
    }

    // ------------------------------------------------------------------------------------------------ model

    /** Kartu katalog/pencarian/top10. [key] kunci judul lengkap (`tp|…`). */
    data class Card(val key: String, val title: String, val cover: String, val year: Int?, val movie: Boolean, val score: Double? = null)

    /** Satu episode daftar tonton. [aired] ISO ("2008-01-20") atau kosong. */
    data class Ep(val season: Int, val no: Int, val title: String, val aired: String, val score: Double? = null)

    /** Metadata satu judul dari halaman detail. [seasons] nomor season serinya (film: kosong). */
    data class Detail(
        val key: String, val title: String, val cover: String, val backdrop: String, val movie: Boolean,
        val year: Int?, val score: Double?, val genres: List<String>, val countries: List<String>,
        val synopsis: String, val duration: String, val contentRating: String, val seasons: List<Int>,
    )

    /** Form tersembunyi di `srcdoc` iframe (`/api/go`): jenis, id, server (`x`), backdrop, season, episode. */
    data class Form(val kind: String, val id: String, val server: String, val bd: String, val season: Int, val no: Int)

    /** Halaman tonton: form pemutar, peta server embed, dropdown season, dan daftar episode season ini. */
    data class Watch(
        val key: String, val movie: Boolean, val id: String, val season: Int, val no: Int,
        val title: String, val seasons: List<Pair<Int, Int>>, val episodes: List<Ep>,
        val form: Form?, val iframeSrc: String, val srvMap: Map<String, String>, val srvDef: String,
    )

    /** Satu varian kualitas dari `__LSV[0]` (`m` = magnet per-bag hash, `q`/`label` = kualitas). */
    data class LsvVar(val m: String, val q: String, val label: String)

    /** Berkas per-hash dari `__LSV[1]`: `r` daftar resolusi, `b` hash pendek, `k` kunci edge. */
    data class LsvFile(val r: List<Int>, val b: String, val k: String)

    /** Subtitle dari `__LSV[2]` / `subfind`: `f` penanda berkas, `n` nama tampil. */
    data class LsvSub(val f: String, val name: String)

    /** Isi `window.__LSV`: [0] varian, [1] berkas, [2] subtitle, [12] kode → nama bahasa. */
    data class Lsv(val variants: List<LsvVar>, val files: Map<String, LsvFile>, val subs: List<LsvSub>, val langs: Map<String, String>)

    /** Balasan API KeepFast (`data-api`): `src` = halaman pemutar Stella, `error` = "busy"/"maintenance"/… */
    data class Kf(val src: String, val error: String)

    /** Konfigurasi pemutar Vip (halaman Stella): API stream film, API dasar seri, token API sekali pakai. */
    data class VsConfig(val api: String, val streamBase: String, val apiToken: String)

    /** Konfigurasi pemutar VidAPI (vidapi.ru): API data sendiri + token + media yang dimainkan. */
    data class VaConfig(val apiUrl: String, val apiToken: String, val id: String, val movie: Boolean, val season: Int, val no: Int)

    /** Balasan `&stream_urls`: playlist ber-token (`cast_urls`) + token host (`gen_token`). */
    data class StreamResp(val casts: List<String>, val genToken: String)

    /** Kartu genre/negara dari halaman jelajahnya. [type] "movie"/"tv" dari query tautan. */
    data class Tag(val slug: String, val name: String, val type: String)

    // ------------------------------------------------------------------------------------------------ kartu & daftar

    /** Semua kartu katalog (`a.card`) di [html]; kartu tanpa tautan id/judul dilewati. */
    fun cards(html: String, baseUrl: String): List<Card> =
        Jsoup.parse(html, baseUrl).select("a.card").mapNotNull { card(it) }.distinctBy { it.key }

    private fun card(a: Element): Card? {
        val m = ID_HREF.find(a.attr("href")) ?: return null
        val movie = m.groupValues[1] == "movie"
        val title = a.selectFirst("div.card-info h3")?.text()?.trim()?.takeIf { it.isNotEmpty() }
            ?: a.attr("title").trim().takeIf { it.isNotEmpty() }
            ?: return null
        val cover = imgOf(a.selectFirst("div.card-img img"))
        val year = a.select("div.card-info span.text-zinc-500").asSequence()
            .mapNotNull { yearOf(it.text()) }.firstOrNull()
        return Card(keyOf(movie, m.groupValues[2]), title, cover, year, movie)
    }

    /** Kartu Top 10 beranda (`div.top10-card`, judul dari atribut `title` kartu). */
    fun top10(html: String, baseUrl: String): List<Card> =
        Jsoup.parse(html, baseUrl).select("div.top10-card").mapNotNull { wrap ->
            card(wrap.selectFirst("a.card") ?: return@mapNotNull null)
        }.distinctBy { it.key }

    /** Kartu "You may also like" di halaman detail: semua `a.card` yang menunjuk judul lain. */
    fun related(html: String, baseUrl: String, excludeKey: String): List<Card> =
        cards(html, baseUrl).filter { it.key != excludeKey }

    /** true bila masih ada halaman berikutnya (`Page N of M` dengan N < M, atau tautan `Next`). */
    fun nextPage(html: String): Boolean {
        val m = PAGE_OF.find(html)
        if (m != null) {
            val now = m.groupValues[1].toIntOrNull() ?: 1
            val total = m.groupValues[2].toIntOrNull() ?: 0
            return total > now
        }
        return Jsoup.parse(html).select("a").any { it.text().equals("Next", true) }
    }

    /** Hasil `/api/search` (JSON): `results[]{id, media_type, title|name, release_date|first_air_date, poster_path, vote_average}`. */
    fun search(jsonText: String): List<Card> {
        val root = parseObj(jsonText) ?: return emptyList()
        val arr = root.arr("results") ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = o.str("id")?.takeIf { it.toIntOrNull() != null } ?: return@mapNotNull null
            val title = (o.str("title") ?: o.str("name"))?.trim().takeIf { !it.isNullOrEmpty() } ?: return@mapNotNull null
            val movie = (o.str("media_type") ?: "movie").equals("tv", true).not()
            val date = o.str("release_date") ?: o.str("first_air_date")
            Card(keyOf(movie, id), title, posterOf(o.str("poster_path")), yearOf(date.orEmpty()), movie, o.dbl("vote_average"))
        }.distinctBy { it.key }
    }

    /** Kartu genre (`a.genre-card`): slug dari `/genre/{slug}`, nama dari `h3`, jenis dari query `type`. */
    fun genreTags(html: String, baseUrl: String): List<Tag> =
        Jsoup.parse(html, baseUrl).select("a.genre-card").mapNotNull { a ->
            val href = a.attr("href")
            val path = href.substringBefore('?').trim('/')
            if (!path.startsWith("genre/")) return@mapNotNull null
            val slug = path.removePrefix("genre/").trim('/')
            val name = a.selectFirst("h3")?.text()?.trim().takeIf { !it.isNullOrEmpty() } ?: return@mapNotNull null
            val type = Regex("""[?&]type=(movie|tv)""").find(href)?.groupValues?.get(1).orEmpty()
            Tag(slug, name, type)
        }.distinctBy { it.slug }

    /** Kartu negara (`a.network-card`): kode ISO-2 dari `/country/{iso}`, nama dari `h3`. */
    fun countryTags(html: String, baseUrl: String): List<Tag> =
        Jsoup.parse(html, baseUrl).select("a.network-card").mapNotNull { a ->
            val path = a.attr("href").substringBefore('?').trim('/')
            if (!path.startsWith("country/")) return@mapNotNull null
            val code = path.removePrefix("country/").trim('/').uppercase()
            val name = a.selectFirst("h3")?.text()?.trim().takeIf { !it.isNullOrEmpty() } ?: return@mapNotNull null
            if (code.length != 2 || code.any { it !in 'A'..'Z' }) return@mapNotNull null
            Tag(code, name, Regex("""[?&]type=(movie|tv)""").find(a.attr("href"))?.groupValues?.get(1).orEmpty())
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
        val title = (ld.str("name") ?: doc.selectFirst("h1")?.text())?.trim().takeIf { !it.isNullOrEmpty() } ?: return null

        val info = infoBlocks(doc)
        val year = yearOf(ld.str("datePublished").orEmpty())
            ?: info["Released"]?.let { yearOf(it) }
            ?: yearOf(doc.selectFirst("h1")?.text().orEmpty())
        val genres = listOfNotNull(
            ld.arr("genre").orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p !is JsonNull }?.contentOrNull?.trim() }
                .filter { it.isNotEmpty() }.takeIf { it.isNotEmpty() },
            info["Genre"]?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.takeIf { it.isNotEmpty() },
        ).flatten().distinct()
        val countries = info["Country"]?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        val score = ld.obj("aggregateRating")?.dbl("ratingValue")
            ?: Regex("""IMDB:\s*([\d.]+)""").find(doc.text())?.groupValues?.get(1)?.toDoubleOrNull()
        val ogImage = doc.selectFirst("meta[property='og:image']")?.attr("content")?.trim().orEmpty()
        val poster = imgUp(ogImage.ifBlank { imgOf(doc.selectFirst("div.card-img img, figure img")) }, "w500")
        val backdrop = imgUp(poster, "w1280")
        val synopsis = doc.select("p").firstOrNull { it.hasClass("line-clamp-3") }?.text()?.trim().orEmpty()
        val seasons = seasonNumbers(doc, parsed.id)
            .ifEmpty { (1..(ld.int("numberOfSeasons") ?: 0)).toList() }
        return Detail(
            key = key, title = title, cover = poster, backdrop = backdrop, movie = parsed.movie,
            year = year, score = score, genres = genres, countries = countries, synopsis = synopsis,
            duration = info["Duration"]?.trim().orEmpty(), contentRating = ld.str("contentRating").orEmpty(),
            seasons = seasons,
        )
    }

    /** Nomor season dari kartu season detail (`a.card[href^=/watch/tv/{id}/{n}/…]`, judul "Season N"). */
    private fun seasonNumbers(doc: Document, id: String): List<Int> =
        doc.select("a.card[href]").mapNotNull { a ->
            Regex("""/watch/tv/$id/(\d+)/\d+""").find(a.attr("href"))?.groupValues?.get(1)?.toIntOrNull()
                ?: Regex("""^Season\s+(\d+)$""", RegexOption.IGNORE_CASE).find(a.selectFirst("h3")?.text().orEmpty())
                    ?.groupValues?.get(1)?.toIntOrNull()
        }.filter { it > 0 }.distinct().sorted()

    /** Blok info detail: pasangan `Label:` → nilai (Released, Duration, Genre, Country, …). */
    private fun infoBlocks(doc: Document): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (p in doc.select("p")) {
            val label = p.selectFirst("span.text-zinc-500")?.text()?.trim()?.trimEnd(':') ?: continue
            if (label.isEmpty()) continue
            // nilai ada di span di sebelahnya: teks penuh "Label: nilai" → buang awalan labelnya
            val value = p.text().trim().removePrefix("$label:").trim()
            if (value.isNotEmpty() && !out.containsKey(label)) out[label] = value
        }
        return out
    }

    /** Cari blok JSON-LD bertipe [type]: akar dokumen atau elemen di dalam `@graph`. */
    private fun jsonLd(doc: Document, type: String): JsonObject? {
        for (s in doc.select("script[type=application/ld+json]")) {
            val el = runCatching { JSON.parseToJsonElement(s.data()) }.getOrNull() ?: continue
            (el as? JsonObject)?.let { o ->
                if (o.str("@type")?.contains(type, true) == true) return o
                (o.arr("@graph"))?.forEach { g ->
                    (g as? JsonObject)?.takeIf { it.str("@type")?.contains(type, true) == true }?.let { return it }
                }
            }
        }
        return null
    }

    // ------------------------------------------------------------------------------------------------ halaman tonton

    /** true bila halaman adalah tandingan "Quick check" (tanpa pemutar). */
    fun isQuickCheck(html: String): Boolean =
        Regex("""<title>[^<]*Quick check""", RegexOption.IGNORE_CASE).containsMatchIn(html)

    /**
     * Uraikan halaman tonton `/watch/movie/{id}` atau `/watch/tv/{id}/{s}/{e}`:
     * iframe pemutar (`srcdoc` berisi form `/api/go` atau `src` langsung), `SRV_MAP`/`SRV_DEF`,
     * dropdown season (`Season N (M eps)`), dan daftar episode season ini. null = Quick check / bukan halaman tonton.
     */
    fun watch(html: String, baseUrl: String, key: String): Watch? {
        if (isQuickCheck(html)) return null
        val parsed = parseKey(key) ?: return null
        val doc = Jsoup.parse(html, baseUrl)
        val frame = doc.selectFirst("iframe#playerFrame") ?: return null
        val srcdoc = frame.attr("srcdoc")
        val form = if (srcdoc.isNotBlank()) formOf(srcdoc) else null
        val (srvMap, srvDef) = srvMapOf(html)
        val title = doc.selectFirst("h1")?.ownText()?.trim()?.takeIf { it.isNotEmpty() }
            ?: Regex("""<title>Watch\s+(.+?)\s*[-·]?\s*(?:S\d+\s*E\d+)?\s*\|""").find(html)?.groupValues?.get(1)?.trim()
            ?: return null
        val seasons = doc.select("select option").mapNotNull { o ->
            val s = o.attr("value").toIntOrNull() ?: return@mapNotNull null
            if (s <= 0) return@mapNotNull null
            s to (Regex("""\((\d+)\s*eps""", RegexOption.IGNORE_CASE).find(o.text())?.groupValues?.get(1)?.toIntOrNull() ?: 0)
        }.distinctBy { it.first }
        val episodes = doc.select("a.episode-btn").mapNotNull { a ->
            val href = a.attr("href")
            val m = Regex("""/watch/tv/(\d+)/(\d+)/(\d+)""").find(href) ?: return@mapNotNull null
            val no = a.selectFirst(".ep-num")?.text()?.trim()?.trimStart('#')?.toIntOrNull()
                ?: m.groupValues[3].toIntOrNull() ?: return@mapNotNull null
            val title = a.selectFirst("p")?.text()?.trim().takeIf { !it.isNullOrEmpty() }.orEmpty()
            val meta = a.select("p").lastOrNull()?.text().orEmpty()
            val parts = meta.split('·')
            val aired = parts.firstOrNull { MONTHS.any { mo -> it.contains(mo.key) } }?.let(::airedIso).orEmpty()
            val score = parts.firstOrNull { it.contains('★') }?.let { Regex("""([\d.]+)""").find(it)?.value?.toDoubleOrNull() }
            Ep(m.groupValues[2].toIntOrNull() ?: parsed.season, no, title, aired, score)
        }.distinctBy { it.no }
        return Watch(
            key = key, movie = parsed.movie, id = parsed.id, season = parsed.season, no = parsed.no,
            title = title, seasons = seasons, episodes = episodes, form = form,
            iframeSrc = frame.attr("src").trim(), srvMap = srvMap, srvDef = srvDef,
        )
    }

    /** Form GET `/api/go` di dalam `srcdoc`: input tersembunyi `t,id,x,bd,s,e`. */
    fun formOf(srcdoc: String): Form? {
        val f = Jsoup.parse(srcdoc).selectFirst("form") ?: return null
        fun v(name: String) = f.selectFirst("input[name=$name]")?.attr("value")?.trim().orEmpty()
        val id = v("id")
        if (id.isBlank()) return null
        return Form(v("t"), id, v("x"), v("bd"), v("s").toIntOrNull() ?: 0, v("e").toIntOrNull() ?: 0)
    }

    /** `var SRV_MAP={…}` + `SRV_DEF="…"`. Peta kosong bila halaman tidak memakainya. */
    fun srvMapOf(html: String): Pair<Map<String, String>, String> {
        val raw = braceText(html, "SRV_MAP=", '{', '}')
        val obj = raw?.let { parseObj(it) }
        val map = obj?.entries?.mapNotNull { (k, v) ->
            (v as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.takeIf { it.isNotBlank() }?.let { k to it }
        }?.toMap().orEmpty()
        val def = SRV_DEF_RE.find(html)?.groupValues?.get(1)?.trim().takeIf { !it.isNullOrEmpty() } ?: "keepfast"
        return map to def
    }

    /** `data-api` iframe KeepFast (`iframe#pf[data-api]`). */
    fun keepfastApi(html: String): String? {
        val a = Jsoup.parse(html).selectFirst("iframe#pf")?.attr("data-api")?.trim().takeIf { !it.isNullOrEmpty() }
        return a?.replace("&amp;", "&")
    }

    /** `data-api` elemen pemutar embed apa pun (KeepFast/VidAPI `iframe#pf`, Vip `iframe#player_iframe`); `&amp;` dibetulkan. */
    fun embedDataApi(html: String): String? {
        for (el in Jsoup.parse(html).select("[data-api]")) {
            val a = el.attr("data-api").replace("&amp;", "&").trim()
            if (a.isNotEmpty()) return a
        }
        return null
    }

    /** `window.CFG` halaman Stella Vip → `playerUrl` (alamat halaman pemutarnya; bisa relatif). */
    fun vsCfg(html: String): String? =
        braceText(html, "window.CFG =", '{', '}')?.let { parseObj(it)?.str("playerUrl")?.takeIf { p -> p.isNotBlank() } }

    /** `window.CONFIG` halaman pemutar Vip: `api` (film, sudah memuat `&stream_urls`), `streamBase` (seri), `apiToken`. */
    fun vsConfig(html: String): VsConfig? {
        val o = braceText(html, "window.CONFIG =", '{', '}')?.let { parseObj(it) } ?: return null
        val tok = o.str("apiToken")?.takeIf { it.isNotBlank() } ?: return null
        val api = o.str("api").orEmpty()
        val base = o.str("streamBase").orEmpty()
        if (api.isBlank() && base.isBlank()) return null
        return VsConfig(api, base, tok)
    }

    /** `const CONFIG = {…}` halaman pemutar VidAPI: `streamDataApiUrl` + `apiToken` + media (film/seri). */
    fun vaConfig(html: String): VaConfig? {
        val o = braceText(html, "const CONFIG =", '{', '}')?.let { parseObj(it) } ?: return null
        val url = o.str("streamDataApiUrl")?.takeIf { it.startsWith("http", true) } ?: return null
        val tok = o.str("apiToken")?.takeIf { it.isNotBlank() } ?: return null
        val id = o.str("mediaId")?.takeIf { it.isNotBlank() } ?: return null
        return VaConfig(url, tok, id, o.str("mediaType") != "tv", o.int("season") ?: 0, o.int("episode") ?: 0)
    }

    /** Balasan `&stream_urls`: `cast_urls` (playlist `/plac/`) + `gen_token` (token host playlist). */
    fun streamResp(jsonText: String): StreamResp {
        val o = parseObj(jsonText)
        val casts = o?.obj("data")?.arr("cast_urls").orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p !is JsonNull }?.contentOrNull }
            .filter { it.startsWith("http", true) }
        val genToken = (o?.get("gen_token") as? JsonPrimitive)
            ?.takeIf { it !is JsonNull && it.isString }?.contentOrNull.orEmpty()
        return StreamResp(casts, genToken)
    }

    /** Master HLS ber-token di body (varian iOS `/pli/`) dari playlist Chromecast `/plac/<P>/master.m3u8`. null bila bentuk lain. */
    fun pliMaster(castUrl: String, token: String): String? {
        val i = castUrl.indexOf("/plac/")
        if (i < 0 || token.isBlank()) return null
        val p = castUrl.substring(i + 6).substringBefore('/')
        if (p.isBlank()) return null
        return castUrl.substring(0, i) + "/pli/" + p + "/master.m3u8?token=" + token
    }

    /** Urutan server Direct: Vip (utama) → KeepFast → VidAPI; kunci yang tidak ada di peta dilewati. */
    fun directServers(srvMap: Map<String, String>): List<String> =
        listOf("vip", "keepfast", "vidapiru").filter { srvMap.containsKey(it) }

    /** Paling banyak server web yang ditawarkan saat semua Direct gagal. */
    const val MAX_EMBEDS = 3

    /** Server web cadangan: Vip dan KeepFast dulu, lalu bawaan situs ([srvDef]), lalu urutan situs; paling banyak [MAX_EMBEDS]. */
    fun embedServers(srvMap: Map<String, String>, srvDef: String): List<String> =
        (listOf("vip", "keepfast", srvDef) + srvMap.keys).distinct().filter { srvMap.containsKey(it) }.take(MAX_EMBEDS)

    // ------------------------------------------------------------------------------------------------ KeepFast → Stella → edge

    /** Isi `window.__LSV=[...]`: varian kualitas, berkas per-hash, subtitle, dan peta bahasa. */
    fun lsv(html: String): Lsv? {
        val raw = braceText(html, "__LSV=", '[', ']') ?: return null
        val arr = runCatching { JSON.parseToJsonElement(raw) as? JsonArray }.getOrNull() ?: return null
        val variants = (arr.getOrNull(0) as? JsonArray).orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val m = o.str("m") ?: return@mapNotNull null
            LsvVar(m, o.str("q").orEmpty(), o.str("label").orEmpty())
        }
        val files = (arr.getOrNull(1) as? JsonObject)?.entries?.mapNotNull { (hash, v) ->
            val o = v as? JsonObject ?: return@mapNotNull null
            hash to LsvFile(
                r = (o.arr("r")).orEmpty().mapNotNull { (it as? JsonPrimitive)?.intOrNull },
                b = o.str("b").orEmpty(), k = o.str("k").orEmpty(),
            )
        }?.toMap().orEmpty()
        val subs = (arr.getOrNull(2) as? JsonArray).orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val f = o.str("f") ?: o.str("file") ?: return@mapNotNull null
            LsvSub(f, o.str("n") ?: o.str("name") ?: o.str("label") ?: "")
        }
        val langs = (arr.getOrNull(12) as? JsonObject)?.entries?.mapNotNull { (k, v) ->
            (v as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.let { k to it }
        }?.toMap().orEmpty()
        return Lsv(variants, files, subs, langs)
    }

    /**
     * Varian menurut urutan dicoba: 1080p ke bawah dari yang tertinggi, lalu di atas 1080p, lalu yang tidak menyebut resolusinya.
     * Urutan situs tidak bisa dipakai: 720p sering ditulis sebelum 1080p.
     */
    fun byResolution(variants: List<LsvVar>): List<LsvVar> =
        variants.sortedBy { v -> val r = resOf(v); if (r == 0) Int.MAX_VALUE else if (r <= 1080) 1080 - r else r }

    private fun resOf(v: LsvVar): Int = listOf(v.q, v.label).firstNotNullOfOrNull { s ->
        if (s.contains("4k", true)) 2160 else RES_RE.find(s)?.value?.toInt()
    } ?: 0

    /** Hash info-hash magnet varian (`magnet:?xt=urn:btih:HASH`), atau hash pendek `b` bila magnet kosong. */
    fun variantHash(v: LsvVar): String =
        BTIH_RE.find(v.m)?.groupValues?.get(1).orEmpty()

    /** Alamat edge lightserv: `<origin>/lightserv/edge?h={hash}&p={kunci}`; null bila datanya kurang. */
    fun edgeUrl(origin: String, hash: String, file: LsvFile?): String? {
        if (hash.isBlank() || origin.isBlank()) return null
        val k = file?.k.orEmpty()
        val p = if (k.isBlank()) "" else "&p=$k"
        val o = origin.trimEnd('/')
        return "$o/lightserv/edge?h=$hash$p"
    }

    /** Balasan edge: daftar URL master (`{"u":[...]}`). */
    fun edge(jsonText: String): List<String> =
        parseObj(jsonText)?.arr("u").orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p !is JsonNull }?.contentOrNull }
            .filter { it.startsWith("http", true) }

    /** Balasan API KeepFast: `{"src":…}` / `{"error":"busy"}`. */
    fun kf(jsonText: String): Kf {
        val o = parseObj(jsonText)
        return Kf(o?.str("src").orEmpty(), o?.str("error").orEmpty())
    }

    /** Balasan `subfind`: `{"l":[{"f":…,"n":…}]}`. */
    fun subfind(jsonText: String): List<LsvSub> =
        parseObj(jsonText)?.arr("l").orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val f = o.str("f") ?: return@mapNotNull null
            LsvSub(f, o.str("n").orEmpty())
        }

    /** Semua alamat media langsung (.m3u8/.mp4) yang tampak di [html]. */
    fun mediaUrls(html: String): List<String> = (M3U8_RE.findAll(html) + MP4_RE.findAll(html)).map { it.value }.distinct().toList()

    // ------------------------------------------------------------------------------------------------ bantuan

    private fun parseObj(raw: String): JsonObject? = runCatching { JSON.parseToJsonElement(raw) as? JsonObject }.getOrNull()

    private fun JsonObject.str(k: String): String? =
        (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull

    private fun JsonObject.int(k: String): Int? = (this[k] as? JsonPrimitive)?.let { p ->
        if (p is JsonNull) null else p.intOrNull ?: p.contentOrNull?.toIntOrNull()
    }

    private fun JsonObject.dbl(k: String): Double? = (this[k] as? JsonPrimitive)?.let { p ->
        if (p is JsonNull) null else p.doubleOrNull ?: p.contentOrNull?.toDoubleOrNull()
    }

    private fun JsonObject.arr(k: String): JsonArray? = this[k] as? JsonArray
    private fun JsonObject.obj(k: String): JsonObject? = this[k] as? JsonObject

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
    private fun imgUp(url: String, size: String): String {
        if (url.isBlank()) return ""
        return Regex("""(image\.tmdb\.org/t/p/)(w\d+|original)/""", RegexOption.IGNORE_CASE).replace(url) { "${it.groupValues[1]}$size/" }
    }

    private fun yearOf(raw: String): Int? = YEAR_RE.find(raw)?.value?.toIntOrNull()

    /** "Jan 20, 2008" → "2008-01-20"; bentuk lain dikembalikan apa adanya (dipotong 10 karakter bila sudah ISO). */
    private fun airedIso(raw: String): String {
        val t = raw.trim()
        val m = Regex("""([A-Za-z]{3})\s+(\d{1,2}),\s*((?:19|20)\d{2})""").find(t) ?: return t.take(10)
        val mo = MONTHS[m.groupValues[1]] ?: return t.take(10)
        return "%s-%s-%02d".format(m.groupValues[3], mo, m.groupValues[2].toIntOrNull() ?: 0)
    }

    /** Potongan JSON berimbang setelah [marker] (peka tanda kutip & lambang balik). */
    private fun braceText(html: String, marker: String, open: Char, close: Char): String? {
        val i = html.indexOf(marker)
        if (i < 0) return null
        val start = html.indexOf(open, i)
        if (start < 0) return null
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
                c == close -> {
                    depth--
                    if (depth == 0) return html.substring(start, j + 1)
                }
            }
        }
        return null
    }
}
