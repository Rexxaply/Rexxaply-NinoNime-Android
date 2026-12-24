package com.ninonime.app.data.source.animeindo

import com.ninonime.app.data.source.EpisodeMerge
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLDecoder
import java.util.Locale

/**
 * Pembaca HTML AnimeIndo (NinoNime 3). Berkas MURNI (Jsoup + stdlib, tanpa Android), dites di jvm-tests.
 * Bentuk halaman mengikuti HTML asli: beranda `div.menu a > div.list-anime`, cari `table.otable`,
 * detail `h1`, `div.ep a[href]`, server `a.server[data-video]` + `iframe#tontonin[src]`.
 * Pemutar milik situs di play.xtwap.top memakai JWPlayer (HLS / MP4) dan mewajibkan Referer situs.
 */
object AnimeIndoParser {
    data class Card(val path: String, val title: String, val cover: String, val eps: Int? = null)
    data class Ep(val noText: String, val number: Int, val title: String, val href: String)
    data class Detail(val path: String, val title: String, val cover: String, val synopsis: String, val genres: List<String>, val episodes: List<Ep>)
    data class Server(val url: String, val label: String)

    private val SCHEME_HOST = Regex("^https?://[^/]+", RegexOption.IGNORE_CASE)
    private val EP_TAIL = Regex("""-episode-\d+(?:\.\d+)?.*$""", RegexOption.IGNORE_CASE)
    private val HLS_RE = Regex("""["']file["']\s*:\s*["']([^"']+\.m3u8[^"']*)["']""", RegexOption.IGNORE_CASE)
    private val MP4_RE = Regex("""https?://[^"'\s<>]+\.mp4[^"'\s<>]*""", RegexOption.IGNORE_CASE)

    private fun resolve(baseUrl: String, raw: String): String {
        val u = raw.trim()
        if (u.isEmpty()) return ""
        if (u.startsWith("http://", true) || u.startsWith("https://", true)) return u
        if (u.startsWith("//")) return "https:$u"
        val origin = SCHEME_HOST.find(baseUrl.trim())?.value ?: baseUrl.trim().trimEnd('/')
        if (u.startsWith("/")) return origin + u
        return baseUrl.trim().trimEnd('/') + "/" + u
    }

    fun pathOf(baseUrl: String, raw: String): String {
        val abs = resolve(baseUrl, raw).substringBefore('#').substringBefore('?')
        val p = SCHEME_HOST.replace(abs, "").trim('/')
        return if (p.isEmpty()) "/" else "/$p/"
    }

    private fun imgOf(el: Element, baseUrl: String): String {
        val img = el.selectFirst("img") ?: return ""
        val raw = listOf("data-original", "data-src", "data-lazy-src", "src")
            .map { img.attr(it).trim() }
            .firstOrNull { it.isNotEmpty() && !it.contains("loading", true) && !it.startsWith("data:", true) }
            .orEmpty()
        return resolve(baseUrl, raw)
    }

    private fun cleanTitle(raw: String): String = raw.replace(Regex("""\s*Subtitle\s*Indonesia.*""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s*Sub\s*Indo.*""", RegexOption.IGNORE_CASE), "").trim()

    private fun episodeFromHref(href: String): String? = Regex("""-episode-(\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE).find(href)?.groupValues?.get(1)

    private fun menuCards(doc: Document, baseUrl: String): List<Card> = doc.select("div.menu a[href]").mapNotNull { a ->
        val inner = a.selectFirst("div.list-anime") ?: return@mapNotNull null
        val href = a.attr("href").trim()
        if (href.isEmpty()) return@mapNotNull null
        val title = inner.selectFirst("p")?.text()?.trim().orEmpty().ifEmpty { return@mapNotNull null }
        val eps = inner.selectFirst("span.eps")?.text()?.trim()?.toIntOrNull()
        Card(pathOf(baseUrl, href), title, imgOf(inner, baseUrl), eps)
    }.distinctBy { it.path }

    private fun tableCards(doc: Document, baseUrl: String): List<Card> = doc.select("table.otable").mapNotNull { table ->
        val link = table.selectFirst("td.videsc a[href]") ?: table.selectFirst("td.vithumb a[href]") ?: return@mapNotNull null
        val href = link.attr("href").trim()
        if (href.isEmpty()) return@mapNotNull null
        val title = table.selectFirst("td.videsc a[href]")?.text()?.trim().orEmpty()
            .ifEmpty { table.selectFirst("td.vithumb a[href]")?.attr("title")?.trim().orEmpty() }
            .ifEmpty { return@mapNotNull null }
        val cover = imgOf(table.selectFirst("td.vithumb") ?: table, baseUrl)
        Card(pathOf(baseUrl, href), cleanTitle(title), cover)
    }.distinctBy { it.path }

    fun parseHome(doc: Document, baseUrl: String): List<Card> = menuCards(doc, baseUrl)

    fun parseSearch(doc: Document, baseUrl: String): List<Card> {
        val tables = tableCards(doc, baseUrl)
        return if (tables.isNotEmpty()) tables else menuCards(doc, baseUrl)
    }

    fun parseMovies(doc: Document, baseUrl: String): List<Card> = tableCards(doc, baseUrl)

    /** Slug episode "/judul-episode-12/" -> path seri "/anime/judul/". */
    fun episodeToAnimePath(raw: String): String {
        val path = raw.trim().substringBefore('#').substringBefore('?').trimEnd('/')
        val slug = path.substringAfterLast('/')
        val base = EP_TAIL.replace(slug, "").ifEmpty { slug }
        return "/anime/$base/"
    }

    /** Tautan seri dari halaman episode (`div.navi a[href*=/anime/]`), fallback dari slug episode. */
    fun animePathFromEpisode(doc: Document, baseUrl: String, episodePath: String): String {
        val href = doc.selectFirst("div.navi a[href*=/anime/]")?.attr("href").orEmpty().trim()
        if (href.isNotEmpty()) return pathOf(baseUrl, href)
        return episodeToAnimePath(episodePath)
    }

    fun parseDetail(doc: Document, baseUrl: String, path: String): Detail {
        val title = doc.selectFirst("h1.title, h2.title, h1, h2")?.text()?.trim().orEmpty().let(::cleanTitle)
        val cover = imgOf(doc.selectFirst("div.detail") ?: doc.selectFirst("td.vithumb") ?: doc, baseUrl)
        val synopsis = doc.selectFirst("div.detail p, p.des")?.text()?.trim().orEmpty()
        val genres = doc.select("div.detail li a").map { it.text().trim() }.filter { it.isNotEmpty() }.distinct()
        val eps = doc.select("div.ep a[href]").mapNotNull { a ->
            val href = resolve(baseUrl, a.attr("href"))
            val rawNo = a.text().trim().let { t -> EpisodeMerge.normNumber(t) }
                ?: episodeFromHref(href)?.let { EpisodeMerge.normNumber(it) }
                ?: return@mapNotNull null
            val num = rawNo.substringBefore('.').toIntOrNull() ?: return@mapNotNull null
            Ep(rawNo, num, "Episode $rawNo", href)
        }.distinctBy { it.href }.sortedBy { EpisodeMerge.numberValue(it.noText) ?: it.number.toDouble() }
        return Detail(path, title, cover, synopsis, genres, eps)
    }

    /** Buka bungkus `/yup.php?url=<embed>` lalu normalisasi URL. */
    fun unwrapServerUrl(raw: String, baseUrl: String): String {
        var u = raw.trim()
        if (u.contains("yup.php?url=")) {
            u = u.substringAfter("yup.php?url=").substringBefore('&')
            u = runCatching { URLDecoder.decode(u, "UTF-8") }.getOrDefault(u)
        }
        return resolve(baseUrl, u)
    }

    /** Daftar server episode: `a.server[data-video]` + iframe utama `#tontonin`. */
    fun parseServers(doc: Document, baseUrl: String): List<Server> {
        val out = ArrayList<Server>()
        for (a in doc.select("a.server[data-video]")) {
            val raw = a.attr("data-video").trim()
            if (raw.isEmpty()) continue
            val label = a.text().trim().ifEmpty { "Server" }
            out += Server(unwrapServerUrl(raw, baseUrl), label)
        }
        doc.selectFirst("iframe#tontonin")?.attr("src")?.trim()?.takeIf { it.isNotEmpty() }?.let {
            out += Server(unwrapServerUrl(it, baseUrl), "Utama")
        }
        return out.distinctBy { it.url }
    }

    /** HLS dari kode JWPlayer (play.xtwap.top): `"file": "...m3u8..."`; relatif terhadap origin xtwap. */
    fun xtwapHls(html: String, pageUrl: String): String? {
        val raw = HLS_RE.find(html)?.groupValues?.getOrNull(1)?.replace("\\/", "/")?.trim() ?: return null
        val origin = SCHEME_HOST.find(pageUrl.trim())?.value ?: return raw.takeIf { it.startsWith("http", true) }
        return if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) raw
        else if (raw.startsWith("/")) origin + raw
        else origin + "/" + raw
    }

    /** MP4 dari `<source src>` / `<video src>` atau URL .mp4 di skrip halaman pemutar. */
    fun xtwapMp4(html: String): String? {
        val doc = Jsoup.parse(html)
        val fromTag = doc.selectFirst("source[src], video[src]")?.attr("src")?.trim()?.takeIf { it.startsWith("http", true) }
        if (fromTag != null) return fromTag.replace("&amp;", "&")
        return MP4_RE.find(html)?.value?.replace("&amp;", "&")?.replace("\\/", "/")
    }

    /** Kualitas dari parameter `itag` Google Video (18=360p, 59=480p, 22=720p, 37=1080p). */
    fun qualityFromItag(url: String): String = when (Regex("""[?&]itag=(\d+)""").find(url)?.groupValues?.getOrNull(1)) {
        "18" -> "360p"; "59" -> "480p"; "22" -> "720p"; "37" -> "1080p"; else -> "Direct"
    }

    fun isXtwap(url: String): Boolean = url.contains("xtwap.top/", ignoreCase = true)

    /** Server MP4 / MP4 HD AnimeIndo memakai halaman embed mp4upload; video langsung ada di tag `<video src>`. */
    fun isMp4Upload(url: String): Boolean = url.contains("mp4upload.com", ignoreCase = true)

    fun originOf(url: String): String = SCHEME_HOST.find(url.trim())?.value.orEmpty()

    fun prettyLabel(label: String): String {
        val clean = label.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty()) return "Server"
        val titled = Regex("""(^|[\s\-_/])(\p{L})""").replace(clean) { m -> m.groupValues[1] + m.groupValues[2].uppercase(Locale.ROOT) }
        return Regex("""(?<![\p{L}\p{N}])(mp4|hd|fhd|sd|uhd|4k)(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)
            .replace(titled) { it.value.uppercase(Locale.ROOT) }
    }

    /** Kualitas dari label server AnimeIndo: `MP4 HD`/`HD` -> 720p, `MP4`/`SD` -> 480p. */
    fun qualityFromLabel(label: String): String {
        val l = label.trim().lowercase(Locale.ROOT)
        return when {
            Regex("""\b(hd|720p)\b""").containsMatchIn(l) -> "720p"
            Regex("""\b(sd|480p)\b""").containsMatchIn(l) || l == "mp4" -> "480p"
            else -> ""
        }
    }

    /** Nama server di "Pilih Server": `NinoNime 3 - Gdrive`, `NinoNime 3 - MP4` (`MP4 HD` digabung ke MP4). */
    fun displayLabel(label: String): String {
        val l = label.trim().lowercase(Locale.ROOT)
        val name = if (Regex("""\bmp4\b""").containsMatchIn(l)) "MP4" else prettyLabel(label)
        return "NinoNime 3 - $name"
    }
}
