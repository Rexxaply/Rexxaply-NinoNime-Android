package com.ninonime.app.data.source.mynimeku

import com.ninonime.app.data.source.EpisodeMerge
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.util.Locale

/**
 * Pembaca HTML MyNimeku (NinoNime 4). Berkas MURNI (Jsoup + stdlib, tanpa Android), dites di jvm-tests.
 * Selector mengikuti HTML asli situs: widget beranda `li.mynimeku-update-widget__item`, hasil cari
 * `article.mynimeku-search-feed__item`, katalog `/full-list/mix/` `article.mynimeku-mix-feed__item`, detail
 * `h1.komik-series-hero__title`, daftar episode `a.komik-series-chapter-item[data-episode-number]`, tombol server `[data-player-url]`.
 */
object MyNimekuParser {
    data class Card(val path: String, val title: String, val cover: String, val type: String = "", val status: String = "", val eps: Int? = null)
    data class Ep(val noText: String, val number: Int, val title: String, val href: String)
    data class Detail(
        val path: String, val title: String, val alt: String, val cover: String, val synopsis: String, val genres: List<String>,
        val status: String, val airing: Boolean, val type: String, val year: Int?, val season: String, val duration: String,
        val studios: List<String>, val score: Double?, val from: String, val episodes: List<Ep>,
        /** Bergenre/tag Hentai; item seperti ini disembunyikan dari daftar anime reguler NinoNime 4. */
        val hentai: Boolean = false,
    )
    data class Server(val url: String, val label: String, val type: String = "")
    /** Satu stream server yang sudah dikelompokkan per host bersih: `NinoNime 4 - Drive` / `- Proxy` / `- Cloud` + kualitas `720p`/`480p`/`360p`. */
    data class StreamServer(val host: String, val quality: String, val url: String, val type: String = "") {
        val serverName: String get() = "NinoNime 4 - $host"
    }

    private val SCHEME_HOST = Regex("^https?://[^/]+", RegexOption.IGNORE_CASE)
    private val EP_HREF_RE = Regex("""-episode-(\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
    private val NON_ANIME_TYPES = setOf("MANGA", "MANHWA", "MANHUA", "COMIC", "NOVEL")

    private fun resolve(baseUrl: String, raw: String): String {
        val u = raw.trim()
        if (u.isEmpty()) return ""
        if (u.startsWith("http://", true) || u.startsWith("https://", true)) return u
        if (u.startsWith("//")) return "https:$u"
        val origin = SCHEME_HOST.find(baseUrl.trim())?.value ?: baseUrl.trim().trimEnd('/')
        if (u.startsWith("/")) return origin + u
        return baseUrl.trim().trimEnd('/') + "/" + u
    }

    /** Path kanonis "/series/slug/" (tanpa skema/domain/query). */
    fun pathOf(baseUrl: String, raw: String): String {
        val abs = resolve(baseUrl, raw).substringBefore('#').substringBefore('?')
        val p = SCHEME_HOST.replace(abs, "").trim('/')
        return if (p.isEmpty()) "/" else "/$p/"
    }

    private fun imgOf(el: Element, baseUrl: String): String {
        val img = el.selectFirst("img") ?: return ""
        val raw = listOf("data-lazy-src", "data-src", "data-original", "src")
            .map { img.attr(it).trim() }
            .firstOrNull { it.isNotEmpty() && !it.startsWith("data:", true) }
            .orEmpty()
        return resolve(baseUrl, raw)
    }

    fun normalizeType(raw: String): String {
        val t = raw.trim().lowercase(Locale.ROOT)
        return when {
            t.contains("movie") || t.contains("film") -> "Movie"
            t == "bd" || t.contains("blu-ray") || t.contains("bluray") || t.contains("blu ray") -> "BD"
            t == "tv" || t.contains("series") || t.contains("tv series") -> "TV"
            t.contains("ova") -> "OVA"
            t.contains("ona") -> "ONA"
            t.contains("special") -> "Special"
            else -> ""
        }
    }

    private fun statusPair(raw: String): Pair<String, Boolean> {
        val s = raw.trim().lowercase(Locale.ROOT)
        return when {
            s.contains("complete") || s.contains("selesai") || s.contains("tamat") || s.contains("finished") -> "Finished Airing" to false
            s.contains("upcoming") || s.contains("segera") -> "Not yet aired" to false
            s.contains("ongoing") || s.contains("tayang") || s.contains("airing") -> "Currently Airing" to true
            else -> "" to false
        }
    }

    private fun firstNumber(raw: String): Int? = Regex("""\d+""").find(raw)?.value?.toIntOrNull()

    private val HENTAI_WORD = Regex("""(?<![\p{L}\p{N}])hentai(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)
    private val HENTAI_HREF = Regex("""/genre/hentai(?:[/?#]|$)""", RegexOption.IGNORE_CASE)

    private fun hasHentaiToken(raw: String): Boolean =
        HENTAI_WORD.containsMatchIn(raw.replace('-', ' ').replace('_', ' '))

    /** Kartu bergenre/tag/badge/tipe atau berkelas/atribut Hentai (kata Hentai di judul saja tidak dihitung). */
    fun isHentaiCard(el: Element): Boolean {
        for (a in el.attributes()) {
            val k = a.key.lowercase(Locale.ROOT)
            if ((k == "class" || k.startsWith("data-")) && hasHentaiToken(a.value)) return true
        }
        val marks = el.select(
            "a[href*=/genre/], [class*=genre], [class*=tag], [class*=badge], " +
                ".mynimeku-search-feed__type, .mynimeku-mix-feed__type, .mynimeku-update-widget__type, .mynimeku-taxmix-feed__type",
        )
        for (g in marks) {
            if (HENTAI_HREF.containsMatchIn(g.attr("href"))) return true
            if (HENTAI_WORD.containsMatchIn(g.text())) return true
            if (hasHentaiToken(g.className())) return true
        }
        return false
    }

    /** Halaman detail bergenre Hentai: kelas halaman (`genre-hentai`), tautan genre, atau tabel metadata. */
    fun isHentaiDetail(doc: Document): Boolean {
        for (sel in listOf(".komik-series-page", "article", "body")) {
            val el = doc.selectFirst(sel) ?: continue
            if (hasHentaiToken(el.className())) return true
        }
        for (a in doc.select(".komik-series-taxonomy a[href*=/genre/], .komik-series-taxonomy__terms a, a[href*=/genre/hentai]")) {
            if (HENTAI_HREF.containsMatchIn(a.attr("href")) || HENTAI_WORD.containsMatchIn(a.text())) return true
        }
        for (tr in doc.select("table.komik-series-table tr")) {
            val k = tr.selectFirst("th")?.text()?.trim()?.lowercase(Locale.ROOT).orEmpty()
            val v = tr.selectFirst("td")?.text()?.trim().orEmpty()
            if ((k.contains("genre") || k.contains("tag") || k == "type" || k == "tipe") && HENTAI_WORD.containsMatchIn(v)) return true
        }
        return false
    }

    /** Potongan alamat katalog full-list untuk satu jenis, mis. `t:OVA~s:completed~o:popular`. */
    fun mixPath(type: String, status: String, sort: String): String = listOfNotNull(
        "t:" + type.uppercase(Locale.ROOT),
        when (status) { "on" -> "s:on-going"; "done" -> "s:completed"; else -> null },
        when (sort) { "popular" -> "o:popular"; "update" -> "o:modified"; "latest" -> "o:date"; "title" -> "o:az"; "titlereverse" -> "o:za"; else -> null },
    ).joinToString("~")

    /** Kartu seri dari widget beranda / hasil pencarian / katalog full-list. */
    fun parseCards(doc: Document, baseUrl: String): List<Card> {
        val out = ArrayList<Card>()
        val nodes = doc.select("li.mynimeku-update-widget__item, article.mynimeku-search-feed__item, article.mynimeku-mix-feed__item")
        for (el in nodes) {
            val home = el.hasClass("mynimeku-update-widget__item")
            val mix = el.hasClass("mynimeku-mix-feed__item")
            val titleEl = when {
                home -> el.selectFirst("a.mynimeku-update-widget__series-title")
                mix -> el.selectFirst("a.mynimeku-mix-feed__series-title")
                else -> el.selectFirst("a.mynimeku-search-feed__series-title")
            }
            val link = titleEl?.attr("href").orEmpty().ifBlank {
                el.selectFirst("a[href*=/series/], a[href*=/komik/]")?.attr("href").orEmpty()
            }
            val path = pathOf(baseUrl, link)
            if (!path.startsWith("/series/")) continue
            val title = titleEl?.text()?.trim().orEmpty().ifBlank {
                el.selectFirst("img[alt]")?.attr("alt")?.trim().orEmpty()
            }
            if (title.isEmpty()) continue
            val typeRaw = when {
                home -> el.selectFirst(".mynimeku-update-widget__type")
                mix -> el.selectFirst(".mynimeku-mix-feed__type")
                else -> el.selectFirst(".mynimeku-search-feed__type")
            }?.text()?.trim().orEmpty()
            if (typeRaw.uppercase(Locale.ROOT) in NON_ANIME_TYPES) continue
            if (isHentaiCard(el)) continue
            val cover = imgOf(el, baseUrl)
            val statusRaw = when {
                home -> el.selectFirst(".mynimeku-update-widget__status")
                mix -> el.selectFirst(".mynimeku-mix-feed__status")
                else -> el.selectFirst(".mynimeku-search-feed__status")
            }?.text()?.trim().orEmpty()
            val pill = if (home) el.selectFirst(".mynimeku-update-widget__latest-pill")?.text().orEmpty() else ""
            out += Card(path, title, cover, normalizeType(typeRaw), statusPair(statusRaw).first, firstNumber(pill))
        }
        return out.distinctBy { it.path }
    }

    /** Detail seri: metadata + daftar episode (nomor leading-zero/desimal dipertahankan di [Ep.noText]). */
    fun parseDetail(doc: Document, baseUrl: String, path: String): Detail {
        val title = doc.selectFirst("h1.komik-series-hero__title")?.text()?.trim().orEmpty().ifBlank { doc.selectFirst("h1")?.text()?.trim().orEmpty() }
        val cover = imgOf(doc.selectFirst(".komik-series-hero__cover") ?: doc, baseUrl)
        val info = HashMap<String, String>()
        for (tr in doc.select("table.komik-series-table tr")) {
            val k = tr.selectFirst("th")?.text()?.trim().orEmpty().lowercase(Locale.ROOT)
            val v = tr.selectFirst("td")?.text()?.trim().orEmpty()
            if (k.isNotEmpty()) info[k] = v
        }
        val statusRaw = info["status"].orEmpty()
        val (status, airing) = statusPair(statusRaw)
        val type = normalizeType(info["type"].orEmpty()).ifEmpty { "TV" }
        val alt = listOf("english", "synonyms", "japanese").mapNotNull { info[it]?.takeIf { v -> v.isNotBlank() && !v.equals(title, true) } }
            .distinct().joinToString(", ")
        val synopsis = doc.selectFirst(".komik-series-hero__synopsis .komik-series-entry")?.let { block ->
            val ps = block.select("p").map { it.text().trim() }.filter { it.isNotEmpty() }
            if (ps.isNotEmpty()) ps.joinToString("\n\n") else block.text().trim()
        }.orEmpty()
        val genres = doc.select("a[href*=/genre/]").map { it.text().trim() }
            .filter { it.isNotEmpty() && !it.equals("genre-list", true) && !it.equals("genre list", true) }
            .distinct()
        val score = Regex("""\d+(?:[.,]\d+)?""").find(info["rating"].orEmpty())?.value?.replace(',', '.')?.toDoubleOrNull()
            ?.takeIf { it in 0.1..10.0 }
        val year = Regex("""\b(19\d{2}|20\d{2})\b""").find(info["years"].orEmpty().ifBlank { info["release date"].orEmpty() })?.groupValues?.get(1)?.toIntOrNull()
        val season = info["season"].orEmpty().lowercase(Locale.ROOT).split(' ').firstOrNull().orEmpty()
            .takeIf { it == "winter" || it == "spring" || it == "summer" || it == "fall" }.orEmpty()
        val studios = info["studio"].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }

        val eps = doc.select("a.komik-series-chapter-item[href]").mapNotNull { a ->
            val href = resolve(baseUrl, a.attr("href"))
            var no = a.attr("data-episode-number").trim()
            if (no.isEmpty()) no = EP_HREF_RE.find(href)?.groupValues?.getOrNull(1).orEmpty()
            val norm = EpisodeMerge.normNumber(no) ?: return@mapNotNull null
            val num = norm.substringBefore('.').toIntOrNull() ?: return@mapNotNull null
            val title = a.selectFirst(".komik-series-chapter-item__title")?.text()?.trim().orEmpty().ifEmpty { "Episode $norm" }
            Ep(norm, num, title, href)
        }.distinctBy { it.href }.sortedBy { EpisodeMerge.numberValue(it.noText) ?: it.number.toDouble() }

        return Detail(path, title, alt, cover, synopsis, genres, status, airing, type, year, season, info["duration"].orEmpty(), studios, score, "", eps, isHentaiDetail(doc))
    }

    /** Tombol server di halaman episode: URL pemutar langsung + label host (mis. "DRIVE 720P"). */
    fun parseEpisodeServers(doc: Document, baseUrl: String): List<Server> =
        doc.select("[data-player-url]").mapNotNull { el ->
            val raw = el.attr("data-player-url").trim()
            if (raw.isEmpty()) return@mapNotNull null
            val label = el.attr("data-player-host").trim().ifEmpty { el.attr("data-player-type").trim() }
            Server(resolve(baseUrl, raw), label, el.attr("data-player-type").trim())
        }.distinctBy { it.url }

    /** "DRIVE 720P" -> "Drive 720p", "PROXY 480P" -> "Proxy 480p". */
    fun hostLabel(raw: String): String = raw.trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }.joinToString(" ") { w ->
        if (Regex("""\d+[pP]""").matches(w)) w.lowercase(Locale.ROOT)
        else w.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
    }

    fun qualityOfLabel(raw: String): String = Regex("""\b(2160p|1440p|1080p|720p|480p|360p|240p)\b""", RegexOption.IGNORE_CASE)
        .find(raw)?.groupValues?.get(1)?.lowercase(Locale.ROOT).orEmpty()

    /** Host bersih tanpa angka resolusi: DRIVE → Drive, PROXY → Proxy, CLOUD/public/private → Cloud. */
    fun serverHost(rawLabel: String, url: String = ""): String {
        val l = rawLabel.uppercase(Locale.ROOT)
        val u = url.lowercase(Locale.ROOT)
        return when {
            l.contains("DRIVE") || u.contains("/drive/") -> "Drive"
            l.contains("PROXY") || u.contains("/proxy/") -> "Proxy"
            l.contains("CLOUD") || u.contains("/public/") || u.contains("/private/") -> "Cloud"
            else -> hostLabel(rawLabel).replace(Regex("""\s*\b(?:\d{3,4}[pP]|auto)\b"""), "").trim().ifEmpty { "Server" }
        }
    }

    private val HOST_ORDER = mapOf("Drive" to 0, "Proxy" to 1, "Cloud" to 2)
    private fun qualityRank(q: String): Int = when (q.lowercase(Locale.ROOT)) {
        "2160p" -> 2160; "1440p" -> 1440; "1080p" -> 1080; "720p" -> 720
        "480p" -> 480; "360p" -> 360; "240p" -> 240; else -> 0
    }

    /**
     * Stream server episode yang sudah dikelompokkan untuk lembar "Pilih Server": tiap host jadi SATU nama
     * (`NinoNime 4 - Drive/Proxy/Cloud`), resolusi tetap di field `quality` (720p/480p/360p). Urutan host
     * Drive → Proxy → Cloud; duplikat host+resolusi (mis. Cloud public & private) disisakan satu, mengutamakan `public`.
     */
    fun parseStreamServers(doc: Document, baseUrl: String): List<StreamServer> {
        val out = LinkedHashMap<String, StreamServer>()
        for (s in parseEpisodeServers(doc, baseUrl)) {
            val host = serverHost(s.label, s.url)
            val quality = qualityOfLabel(s.label).ifEmpty { "Auto" }
            val key = "$host|$quality"
            val prev = out[key]
            if (prev == null || (prev.type != "public" && s.type == "public")) {
                out[key] = StreamServer(host, quality, s.url, s.type)
            }
        }
        return out.values.sortedWith(
            compareBy<StreamServer> { HOST_ORDER[it.host] ?: 9 }.thenByDescending { qualityRank(it.quality) },
        )
    }
}
