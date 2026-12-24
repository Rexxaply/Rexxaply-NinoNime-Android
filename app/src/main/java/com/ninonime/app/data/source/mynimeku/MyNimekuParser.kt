package com.ninonime.app.data.source.mynimeku

import com.ninonime.app.data.source.EpisodeMerge
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.util.Locale

/**
 * Pembaca HTML MyNimeku (NinoNime 4). Berkas MURNI (Jsoup + stdlib, tanpa Android), dites di jvm-tests.
 * Selector mengikuti HTML asli situs: widget beranda `li.mynimeku-update-widget__item`, hasil cari
 * `article.mynimeku-search-feed__item`, detail `h1.komik-series-hero__title`, daftar episode
 * `a.komik-series-chapter-item[data-episode-number]`, tombol server `[data-player-url]`.
 */
object MyNimekuParser {
    data class Card(val path: String, val title: String, val cover: String, val type: String = "", val status: String = "", val eps: Int? = null)
    data class Ep(val noText: String, val number: Int, val title: String, val href: String)
    data class Detail(
        val path: String, val title: String, val alt: String, val cover: String, val synopsis: String, val genres: List<String>,
        val status: String, val airing: Boolean, val type: String, val year: Int?, val season: String, val duration: String,
        val studios: List<String>, val score: Double?, val from: String, val episodes: List<Ep>,
    )
    data class Server(val url: String, val label: String, val type: String = "")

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

    /** Kartu seri dari widget beranda / hasil pencarian. */
    fun parseCards(doc: Document, baseUrl: String): List<Card> {
        val out = ArrayList<Card>()
        val nodes = doc.select("li.mynimeku-update-widget__item, article.mynimeku-search-feed__item")
        for (el in nodes) {
            val home = el.hasClass("mynimeku-update-widget__item")
            val titleEl = if (home) el.selectFirst("a.mynimeku-update-widget__series-title") else el.selectFirst("a.mynimeku-search-feed__series-title")
            val link = titleEl?.attr("href").orEmpty().ifBlank {
                el.selectFirst("a[href*=/series/], a[href*=/komik/]")?.attr("href").orEmpty()
            }
            val path = pathOf(baseUrl, link)
            if (!path.startsWith("/series/")) continue
            val title = titleEl?.text()?.trim().orEmpty().ifBlank {
                el.selectFirst("img[alt]")?.attr("alt")?.trim().orEmpty()
            }
            if (title.isEmpty()) continue
            val typeRaw = (if (home) el.selectFirst(".mynimeku-update-widget__type") else el.selectFirst(".mynimeku-search-feed__type"))?.text()?.trim().orEmpty()
            if (typeRaw.uppercase(Locale.ROOT) in NON_ANIME_TYPES) continue
            val cover = imgOf(el, baseUrl)
            val statusRaw = (if (home) el.selectFirst(".mynimeku-update-widget__status") else el.selectFirst(".mynimeku-search-feed__status"))?.text()?.trim().orEmpty()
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

        return Detail(path, title, alt, cover, synopsis, genres, status, airing, type, year, season, info["duration"].orEmpty(), studios, score, "", eps)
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
}
