package com.ninonime.app.data.source.kusonime

import com.ninonime.app.data.source.TitleNorm
import com.ninonime.app.data.source.alqanime.AlqanimeParser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.parser.Parser
import java.util.Locale

/**
 * Pembaca Kusonime (`https://kusonime.com`) untuk Batch Offline. Berkas MURNI (Jsoup + kotlinx.serialization, tanpa API
 * Android), dipakai HP dan diuji di jvm-tests.
 *
 * Kusonime tidak memakai shortlink/safelink untuk tautan unduhan (shrinkearn/tii.la/safelinku/tempel.in hanya iklan),
 * jadi tautan hoster bisa dibaca langsung dari `div#dl .smokeddlrh > .smokeurlrh` (baris `<strong>360P</strong>` lalu
 * anchor hoster dipisah `|`). Yang didukung lewat [AlqanimeParser.classifyBatchLink]: Google Drive, PixelDrain, dan
 * AceFile; hoster lain (TeraBox, Mega.nz, Hxfile, Buzzheavier, Uptobox, Hellabyte, Megaup) diabaikan.
 */
object KusonimeParser {
    const val SUBTITLE_QUALITY = "subtitle"
    const val SUBTITLE_LABEL = "Subtitle (Softsub)"

    data class SearchHit(val id: Int = 0, val slug: String = "", val link: String, val title: String)

    data class Detail(
        val link: String,
        val title: String,
        val cover: String = "",
        val batch: List<AlqanimeParser.Target> = emptyList(),
    )

    private val SCHEME_HOST = Regex("^https?://[^/]+", RegexOption.IGNORE_CASE)
    private val TAG_RE = Regex("""<[^>]+>""")
    private val WS = Regex("""\s+""")
    private val SITE_SUFFIX_RE = Regex("""(?i)\s*\|\s*kusonime(?:\.com)?\s*$""")

    private fun originOf(baseUrl: String): String {
        val m = SCHEME_HOST.find(baseUrl.trim())
        return m?.value ?: baseUrl.trim().trimEnd('/')
    }

    private fun resolveUrl(baseUrl: String, raw: String): String {
        val u = raw.trim()
        if (u.isEmpty()) return ""
        if (u.startsWith("http://", true) || u.startsWith("https://", true)) return u
        if (u.startsWith("//")) return "https:$u"
        val origin = originOf(baseUrl)
        if (origin.isEmpty()) return u
        return if (u.startsWith("/")) origin + u else "$origin/${u.trimStart('/')}"
    }

    private fun plain(raw: String): String {
        val noTags = TAG_RE.replace(raw, " ")
        return Parser.unescapeEntities(noTags, false).replace(WS, " ").trim()
    }

    /** Judul bersih Kusonime: buang tag/entity, akhiran "| Kusonime", "Batch", "Subtitle Indonesia". BD/OVA dipertahankan. */
    fun cleanTitle(raw: String): String {
        val base = plain(raw).replace(SITE_SUFFIX_RE, "").trim()
        return AlqanimeParser.cleanTitle(base)
    }

    private fun cleanQuality(raw: String): String {
        val q = AlqanimeParser.normalizeQuality(plain(raw))
        return if (isSubtitleQuality(q)) SUBTITLE_QUALITY else q
    }

    /** True bila label/kualitas merujuk baris paket subtitle (softsub), mis. "Subtitle" atau "Subtitle (Softsub)". */
    fun isSubtitleQuality(raw: String): Boolean {
        val t = raw.trim().lowercase(Locale.ROOT)
        return t == SUBTITLE_QUALITY || t.contains("subtitle") || t.contains("softsub")
    }

    /** Label tampilan untuk kualitas internal: baris subtitle ditampilkan rapi sebagai "Subtitle (Softsub)". */
    fun qualityLabel(quality: String): String = if (isSubtitleQuality(quality)) SUBTITLE_LABEL else quality

    /** Pencarian WP REST API: `[{"id":..,"slug":"..","link":"..","title":{"rendered":".."}}]`. */
    fun parseSearchJson(text: String): List<SearchHit> {
        val clean = text.trimStart { it == '\uFEFF' || it.isWhitespace() }
        val root = runCatching { Json.parseToJsonElement(clean) }.getOrNull() as? JsonArray ?: return emptyList()
        val out = ArrayList<SearchHit>()
        for (el in root) {
            val o = el as? JsonObject ?: continue
            val link = (o["link"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim()
            val slug = (o["slug"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim()
            val titleObj = o["title"] as? JsonObject
            val rendered = (titleObj?.get("rendered") as? JsonPrimitive)?.contentOrNull
                ?: (o["title"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val title = cleanTitle(rendered)
            if (title.isEmpty()) continue
            val id = (o["id"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0
            out += SearchHit(id = id, slug = slug, link = link, title = title)
        }
        return out
    }

    /** Cadangan pencarian `/?s=<q>`: `div.detpost` + `h2.episodeye a[href][title]`. */
    fun parseSearchHtml(html: String, baseUrl: String): List<SearchHit> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html, baseUrl)
        val out = ArrayList<SearchHit>()
        for (card in doc.select("div.detpost")) {
            val a = card.selectFirst("h2.episodeye a[href]")
                ?: card.selectFirst(".content h2 a[href]")
                ?: card.selectFirst("a[href]") ?: continue
            val link = resolveUrl(baseUrl, a.attr("href"))
            if (link.isEmpty()) continue
            val rawTitle = a.attr("title").ifBlank { a.text() }.ifBlank { card.selectFirst("h2")?.text().orEmpty() }
            val title = cleanTitle(rawTitle)
            if (title.isEmpty()) continue
            out += SearchHit(slug = link.trim('/').substringAfterLast('/'), link = link, title = title)
        }
        return out.distinctBy { it.link }
    }

    private data class Ranked(val score: Int, val order: Int, val hit: SearchHit)

    /**
     * Urutkan hasil pencarian menurut kecocokan judul (longgar, [TitleNorm.matchKey]) dan format BD/TV.
     * Kandidat dengan format yang sama dengan kueri (BD vs TV) diberi nilai lebih tinggi; bila formatnya berbeda
     * tetap jadi cadangan selama judulnya sama. Movie tidak dipasangkan dengan seri.
     */
    fun rankCandidates(queryTitle: String, queryType: String, hits: List<SearchHit>): List<SearchHit> {
        val want = TitleNorm.matchKey(queryTitle, queryType)
        if (want.isEmpty()) return emptyList()
        val wantBd = TitleNorm.isBd(queryTitle) || TitleNorm.isBd(queryType)
        val ranked = hits.mapIndexedNotNull { idx, hit ->
            val key = TitleNorm.matchKey(hit.title, queryType)
            val exact = key == want
            val cut = !exact && (TitleNorm.isCutMatch(queryTitle, hit.title) || TitleNorm.isCutMatch(hit.title, queryTitle))
            if (!exact && !cut) return@mapIndexedNotNull null
            val hitBd = TitleNorm.isBd(hit.title)
            val score = (if (exact) 100 else 0) + (if (hitBd == wantBd) 20 else 0) + (if (!hitBd && !wantBd) 2 else 0)
            Ranked(score, idx, hit)
        }
        return ranked.sortedWith(compareByDescending<Ranked> { it.score }.thenBy { it.order }).map { it.hit }
    }

    fun pickCandidate(queryTitle: String, queryType: String, hits: List<SearchHit>): SearchHit? =
        rankCandidates(queryTitle, queryType, hits).firstOrNull()

    /** Detail dari HTML halaman Kusonime: judul `og:title`, sampul, dan tautan blok `div#dl`. */
    fun parseDetail(html: String, baseUrl: String, link: String): Detail {
        val doc: Document = Jsoup.parse(html, baseUrl)
        val ogTitle = doc.select("meta[property=og:title]").firstNotNullOfOrNull { m ->
            m.attr("content").trim().takeIf { it.isNotEmpty() }
        }.orEmpty()
        val h1 = doc.selectFirst("h1.entry-title")?.text().orEmpty().ifBlank { doc.selectFirst("h1")?.text().orEmpty() }
        val title = cleanTitle(ogTitle.ifBlank { h1 })
        val img = doc.selectFirst("div.post-thumb img, .thumb img, img.wp-post-image")
        val imgRaw = if (img != null) {
            listOf("data-src", "data-lazy-src", "data-original", "src")
                .map { img.attr(it).trim() }
                .firstOrNull { it.isNotEmpty() && !it.startsWith("data:", true) }
                .orEmpty()
        } else ""
        val ogImg = doc.select("meta[property=og:image]").firstNotNullOfOrNull { m ->
            m.attr("content").trim().takeIf { it.isNotEmpty() }
        }.orEmpty()
        val cover = resolveUrl(baseUrl, imgRaw.ifBlank { ogImg })

        val out = ArrayList<AlqanimeParser.Target>()
        val seen = HashSet<String>()
        val blocks = doc.select("div#dl .smokeddlrh, div#dl .smokeddl")
        blocks.forEachIndexed { blockIdx, block ->
            for (row in block.select(".smokeurlrh, .smokeurl")) {
                val qRaw = row.selectFirst("strong")?.text().orEmpty().trim()
                val quality = cleanQuality(qRaw).ifBlank { "Batch" }
                for (a in row.select("a[href]")) {
                    if (a.closest("del") != null) continue        // hoster ditandai mati oleh Kusonime
                    val abs = resolveUrl(baseUrl, a.attr("href"))
                    val t = AlqanimeParser.classifyBatchLink(abs, quality) ?: continue
                    val key = "$blockIdx|${t.kind}|${t.hoster}|${t.url}|${t.quality}|${t.direct}|${t.folderKey}"
                    if (seen.add(key)) out += t.copy(block = blockIdx)
                }
            }
        }
        return Detail(link = link, title = title, cover = cover, batch = out)
    }

    /** Resolusi batch yang tersedia (mis. 1080p/720p/480p/360p) lalu paket "Subtitle (Softsub)" di bawahnya. */
    fun batchQualities(detail: Detail): List<String> = detail.batch
        .map { qualityLabel(it.quality.ifBlank { "Batch" }) }
        .distinct()
        .sortedWith(
            compareBy<String> { if (isSubtitleQuality(it)) 1 else 0 }
                .thenByDescending { AlqanimeParser.heightOf(it) }
                .thenBy { it.lowercase(Locale.ROOT) },
        )

    /** Target yang cocok dengan [quality] (boleh berupa label "Subtitle (Softsub)"). */
    fun targetsFor(detail: Detail, quality: String): List<AlqanimeParser.Target> {
        val want = when {
            quality.equals("Batch", true) -> ""
            isSubtitleQuality(quality) -> SUBTITLE_QUALITY
            else -> AlqanimeParser.normalizeQuality(quality)
        }
        return detail.batch.filter { it.quality == want }.ifEmpty {
            if (want.isEmpty()) detail.batch else emptyList()
        }
    }

    /** Seperti [resolveUrl] tetapi dipakai pemanggil luar bila perlu. */
    fun absoluteUrl(baseUrl: String, raw: String): String = resolveUrl(baseUrl, raw)
}
