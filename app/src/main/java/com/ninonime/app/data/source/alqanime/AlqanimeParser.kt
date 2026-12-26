package com.ninonime.app.data.source.alqanime

import com.ninonime.app.data.source.TitleNorm
import com.ninonime.app.data.source.samehadaku.MediaFire
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

/**
 * Pembaca HTML Alqanime + JSON API MediaFire. Berkas MURNI (Jsoup + stdlib + kotlinx.serialization, tanpa API Android),
 * dipakai HP, PC, dan jvm-tests.
 *
 * Halaman detail Alqanime memuat blok `div.soraddl`: `Batch` (arsip .zip/.rar/.7z) dipisah ke [Detail.batch] untuk
 * unduhan offline, `Per Episode` berisi tautan MediaFire/hoster per kualitas (file episode atau folder per kualitas,
 * kadang dibungkus ouo.io). Folder MediaFire dibaca lewat API `folder/get_content.php`; tautan file langsung `.mp4`
 * diambil dari halaman file MediaFire saat diputar.
 */
object AlqanimeParser {
    data class Card(
        val path: String,
        val title: String,
        val cover: String = "",
        val type: String = "",
        val status: String = "",
        val eps: Int? = null,
        val score: Double? = null,
    )

    enum class TargetKind { FILE, FOLDER, OPAQUE }

    /** Satu tautan hoster/ouo dari baris kualitas. [quality] = label baris (mis. "720p"); [direct] = sudah alamat file langsung. */
    data class Target(
        val quality: String,
        val kind: TargetKind,
        val url: String,
        val direct: Boolean = false,
        val folderKey: String = "",
        val hoster: AlqanimeHosters.Hoster? = null,
        val id: String = "",
        /** Nomor blok unduhan (Kusonime: tiap blok = satu bagian episode/arsip terpisah). */
        val block: Int = 0,
    )

    /**
     * Satu episode hasil pembaca. [label] = judul blok untuk episode khusus / penanda END; [special] = Movie/OVA/Spesial;
     * [end] = penanda tamat ([END]/[FINAL]); [range] = berasal dari blok folder/rentang (Per Episode) yang isinya dibaca
     * saat diputar; [heading] = judul blok aslinya.
     */
    data class Episode(
        val number: Int,
        val noText: String,
        val targets: List<Target> = emptyList(),
        val label: String = "",
        val special: Boolean = false,
        val end: Boolean = false,
        val range: Boolean = false,
        val heading: String = "",
    )

    data class Detail(
        val path: String,
        val title: String,
        val alt: String = "",
        val cover: String = "",
        val synopsis: String = "",
        val genres: List<String> = emptyList(),
        val status: String = "",
        val airing: Boolean = false,
        val type: String = "",
        val year: Int? = null,
        val season: String = "",
        val duration: String = "",
        val studios: List<String> = emptyList(),
        val score: Double? = null,
        val episodeCount: Int? = null,
        val episodes: List<Episode> = emptyList(),
        /** Tautan arsip Batch (satu arsip berisi banyak episode), sudah diklasifikasikan per resolusi & hoster. */
        val batch: List<Target> = emptyList(),
    )

    data class FolderFile(val key: String, val name: String, val url: String, val mime: String = "", val size: Long = 0)

    data class FolderPage(val ok: Boolean, val files: List<FolderFile> = emptyList(), val more: Boolean = false, val chunk: Int = 1)

    /** File di folder yang sudah dipetakan ke nomor episode + kualitas dari namanya. */
    data class MappedFile(val file: FolderFile, val episode: Int?, val quality: String)

    private val SCHEME_HOST = Regex("^https?://[^/]+", RegexOption.IGNORE_CASE)
    private val WS = Regex("""\s+""")
    private val RES_RE = Regex("""(?<![0-9])(2160p|1440p|1080p|720p|480p|360p|240p)(?![A-Za-z0-9])""", RegexOption.IGNORE_CASE)
    private val ARCHIVE_EXT = setOf("zip", "rar", "7z", "tar", "gz")
    private val EP_HEADING_RE = Regex("""(?i)\b(?:episode|eps|ep)\s*#?\s*\(?\s*(\d+(?:\.\d+)?)""")
    private val RANGE_HEADING_RE = Regex("""(?i)\b(?:episode|eps|ep)\s*\(?\s*\d+(?![\d.])\s*(?:[-–—~]\s*\d+)""")
    private val SPECIAL_HEADING_RE = Regex("""(?i)\b(?:movie|spesial|special|ova|film)\b""")
    private val CONNECTOR_SPECIAL_RE = Regex("""(?i)(?:^|\s)[+&]\s*(ova|specials?|sp|spesial)\b""")
    private val END_MARKER = Regex(
        """(?<![\p{L}\p{N}])(end|tamat)(?![\p{L}\p{N}])|[\[(]\s*final\s*[\])]|(?<![\p{L}\p{N}])final\s*${'$'}""",
        RegexOption.IGNORE_CASE,
    )
    private val RANGE_RE = Regex("""(?i)episode\s*\(?\s*(\d+)(?:\s*[-–—~]\s*(\d+))?""")
    private val EP_MARKER_RE = Regex("""(?i)\b(?:episode|eps|ep)\s*[-_.]?#?\s*(\d{1,4})\b""")
    private val SXX_EXX_RE = Regex("""(?i)\bS\d{1,2}\s*[._ -]?\s*E(?:P)?\s*(\d{1,4})\b""")
    private val PAIR_RE = Regex("""(?<!\d)(\d{1,4})\s*\(\s*\d{1,4}\s*\)""")
    private val SEASON_TOKEN_RE = Regex("""(?i)(?<![A-Za-z0-9])S\d{1,2}(?![A-Za-z0-9])""")
    private val YEAR_TOKEN_RE = Regex("""(?<!\d)(?:19|20)\d{2}(?!\d)""")
    private val NOISE_TOKEN_RE = Regex("""(?i)\b(?:x|h)\.?26[45]\b|\b\d{1,2}\s*bit\b|\b(?:aac|hevc|mp4|mkv)\b""")
    private val BRACKET_RE = Regex("""\[[^\]]*]|\([^)]*\)""")
    private val NUM_RE = Regex("""(?<!\d)(\d{1,4})(?!\d)""")
    private val MF_HOST_RE = Regex("""^mediafire\.com$|\.mediafire\.com$""", RegexOption.IGNORE_CASE)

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

    /** Path kanonis "/slug/" dari href. */
    private fun pathOf(baseUrl: String, raw: String): String {
        val abs = resolveUrl(baseUrl, raw).substringBefore('#').substringBefore('?')
        val p = SCHEME_HOST.replace(abs, "").trim('/')
        return if (p.isEmpty()) "/" else "/$p/"
    }

    private fun imgUrl(el: Element, baseUrl: String): String {
        val img = el.selectFirst("img") ?: return ""
        val raw = listOf("data-lazy-src", "data-src", "data-original", "src")
            .map { img.attr(it).trim() }
            .firstOrNull { it.isNotEmpty() && !it.startsWith("data:", true) }
            .orEmpty()
        return resolveUrl(baseUrl, raw)
    }

    fun normalizeType(raw: String): String {
        val t = raw.trim().lowercase(Locale.ROOT)
        return when {
            t == "bd" || t.contains("blu-ray") || t.contains("bluray") || t.contains("blu ray") -> "BD"
            t.contains("movie") || t.contains("film") -> "Movie"
            t == "tv" || t.contains("tv series") || t == "series" -> "TV"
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

    private fun firstNameNumber(raw: String): Int? = Regex("""\d+""").find(raw)?.value?.toIntOrNull()

    /** Judul bersih: buang "Sub Indo", "Batch (Episode ...)", "Episode (NN)", "Eps NN". */
    fun cleanTitle(raw: String): String {
        var t = raw.replace(WS, " ").trim()
        t = t.replace(Regex("""(?i)\s+sub(?:title)?\s+indo(?:nesia)?\b"""), " ")
        t = t.replace(Regex("""(?i)\s+batch\s*\(\s*episode[^)]*\)"""), " ")
        t = t.replace(Regex("""(?i)\s+batch\b"""), " ")
        t = t.replace(Regex("""(?i)\s+episode\s*\(\s*\d+(?:\.\d+)?\s*\)"""), " ")
        t = t.replace(Regex("""(?i)\s+episode\s+\d+(?:\.\d+)?"""), " ")
        t = t.replace(Regex("""(?i)\s+eps\s*\d+(?:\.\d+)?"""), " ")
        return t.replace(WS, " ").trim().trim('-', '–', '—').trim()
    }

    fun normalizeEpisodeNo(raw: String): String? {
        val m = Regex("""(\d+)(?:\.(\d+))?""").find(raw.trim()) ?: return null
        val whole = m.groupValues[1].toIntOrNull()?.toString() ?: return null
        val dec = m.groupValues[2].trimEnd('0')
        return if (dec.isEmpty()) whole else "$whole.$dec"
    }

    fun normalizeQuality(raw: String): String {
        val t = raw.trim().lowercase(Locale.ROOT)
        val m = RES_RE.find(t)
        if (m != null) return m.groupValues[1].lowercase(Locale.ROOT)
        return when {
            t.contains("4k") -> "2160p"
            t == "fhd" || t.contains("fullhd") || t == "full hd" || t.contains("full hd") -> "1080p"
            t == "mp4hd" || t == "hd" -> "720p"
            else -> t
        }
    }

    fun qualityOfName(name: String): String = RES_RE.find(name)?.groupValues?.get(1)?.lowercase(Locale.ROOT).orEmpty()

    fun heightOf(quality: String): Int {
        val q = quality.trim().lowercase(Locale.ROOT)
        if (q.contains("4k")) return 2160
        val m = Regex("""(\d{3,4})p""").find(q) ?: return 0
        return m.groupValues[1].toIntOrNull() ?: 0
    }

    /** Nomor episode dari nama file MediaFire (mis. `…_S2_13_360p.mp4`, `…_BD_01(13)_360p.mp4`, `… EP 01 [1080p].mp4`). */
    fun extractEpisode(name: String): Int? {
        val base = name.substringBeforeLast('.').substringAfterLast('/')
        SXX_EXX_RE.find(base)?.let { return it.groupValues[1].toIntOrNull() }
        EP_MARKER_RE.find(base)?.let { return it.groupValues[1].toIntOrNull() }
        PAIR_RE.find(base)?.let { return it.groupValues[1].toIntOrNull() }
        var t = base
        t = RES_RE.replace(t, " ")
        t = SEASON_TOKEN_RE.replace(t, " ")
        t = NOISE_TOKEN_RE.replace(t, " ")
        t = BRACKET_RE.replace(t, " ")
        t = YEAR_TOKEN_RE.replace(t, " ")
        val nums = NUM_RE.findAll(t).mapNotNull { it.groupValues[1].toIntOrNull() }.toList()
        return nums.lastOrNull() ?: nums.firstOrNull()
    }

    fun folderKey(url: String): String {
        val trimmed = url.trim()
        val path = runCatching { URI(trimmed).rawPath.orEmpty() }.getOrDefault("")
        val seg = path.split('/').filter { it.isNotEmpty() }
        val at = seg.indexOfFirst { it.equals("folder", true) }
        if (at >= 0 && seg.size > at + 1) return seg[at + 1]
        val q = Regex("""(?:folderkey|folder_key)=([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE).find(trimmed)
        return q?.groupValues?.get(1).orEmpty()
    }

    /** Nama file dari URL halaman file / alamat langsung MediaFire. */
    fun fileNameFromUrl(url: String): String {
        val path = runCatching { URI(url.trim()).rawPath.orEmpty() }.getOrDefault("")
        val seg = path.split('/').filter { it.isNotEmpty() }
        val raw = seg.lastOrNull { it.contains('.') && !it.equals("file", true) && !it.equals("download", true) }
            ?: seg.lastOrNull().orEmpty()
        return runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
    }

    private fun isArchiveName(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase(Locale.ROOT).substringBefore('?').substringBefore('#') in ARCHIVE_EXT

    private fun mediaFireFileId(url: String): String {
        val path = runCatching { URI(url.trim()).rawPath.orEmpty() }.getOrDefault("")
        val seg = path.split('/').filter { it.isNotEmpty() }
        val at = seg.indexOfFirst { it.equals("file", true) || it.equals("file_premium", true) || it.equals("download", true) }
        return if (at >= 0 && seg.size > at + 1) seg[at + 1] else ""
    }

    /**
     * Klasifikasi tautan menjadi target MediaFire. Tautan non-MediaFire (GoFile/AceFile/PixelDrain/...) → null.
     * File arsip MediaFire (.zip/.rar/.7z) → null supaya Batch tidak ikut; tautan ouo.io → [TargetKind.OPAQUE].
     */
    fun classifyMf(raw: String, quality: String = ""): Target? {
        val u = raw.trim().let { if (it.startsWith("//")) "https:$it" else it }
        if (!u.startsWith("http://", true) && !u.startsWith("https://", true)) return null
        val uri = runCatching { URI(u) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        val path = uri.rawPath.orEmpty()
        val query = uri.rawQuery
        val base = "https://$host$path" + (query?.let { "?$it" } ?: "")
        val q = normalizeQuality(quality)
        val bare = host.removePrefix("www.")
        if (bare == "ouo.io" || bare.endsWith(".ouo.io") || bare == "ouo.press" || bare.endsWith(".ouo.press")) {
            return Target(q, TargetKind.OPAQUE, base)
        }
        if (!MF_HOST_RE.containsMatchIn(host)) return null
        if (Regex("""^download\d*\.mediafire\.com$""", RegexOption.IGNORE_CASE).matches(host)) {
            val name = fileNameFromUrl(base)
            if (isArchiveName(name)) return null
            return Target(q, TargetKind.FILE, base, direct = true, hoster = AlqanimeHosters.Hoster.MEDIAFIRE, id = name)
        }
        if (path.startsWith("/folder/", true)) {
            val key = folderKey(base)
            if (key.isEmpty()) return null
            return Target(q, TargetKind.FOLDER, base, folderKey = key, hoster = AlqanimeHosters.Hoster.MEDIAFIRE, id = key)
        }
        if (path.startsWith("/file/", true) || path.startsWith("/file_premium/", true) || path.startsWith("/download/", true) ||
            (path.trim('/').isEmpty() && query != null)
        ) {
            val ext = MediaFire.slugExt(base)
            if (ext in ARCHIVE_EXT) return null
            if (ext.isEmpty() && isArchiveName(fileNameFromUrl(base))) return null
            return Target(
                q, TargetKind.FILE, base,
                hoster = AlqanimeHosters.Hoster.MEDIAFIRE, id = mediaFireFileId(base),
            )
        }
        return null
    }

    /**
     * Klasifikasi satu tautan dari blok unduhan: MediaFire, PixelDrain (`/u/{id}` file langsung, `/l/{id}` daftar),
     * GoFile (`/d/{id}` wadah folder), AceFile (`/player/{id}`), Krakenfiles (embed), ouo.io (OPAQUE). Hoster yang
     * diabaikan (Archivd/TeraBox/Mega), ReShare, arsip, dan host tak dikenal → null.
     */
    fun classifyLink(raw: String, quality: String = ""): Target? {
        val u = raw.trim().let { if (it.startsWith("//")) "https:$it" else it }
        if (!u.startsWith("http://", true) && !u.startsWith("https://", true)) return null
        val uri = runCatching { URI(u) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        val path = uri.rawPath.orEmpty()
        val query = uri.rawQuery
        val base = "https://$host$path" + (query?.let { "?$it" } ?: "")
        val q = normalizeQuality(quality)
        if (AlqanimeHosters.isOuoHost(host)) return Target(q, TargetKind.OPAQUE, base)
        val hoster = AlqanimeHosters.hosterOf(base) ?: return null
        if (hoster == AlqanimeHosters.Hoster.MEDIAFIRE) {
            return classifyMf(base, quality)?.let { it.copy(hoster = AlqanimeHosters.Hoster.MEDIAFIRE) }
        }
        if (AlqanimeHosters.isArchiveUrl(base)) return null
        return when (hoster) {
            AlqanimeHosters.Hoster.PIXELDRAIN -> {
                val listId = AlqanimeHosters.pixelDrainListId(base)
                if (listId != null) {
                    Target(
                        q, TargetKind.FOLDER, base, folderKey = listId,
                        hoster = AlqanimeHosters.Hoster.PIXELDRAIN, id = listId,
                    )
                } else {
                    val fileId = AlqanimeHosters.pixelDrainFileId(base) ?: return null
                    Target(
                        q, TargetKind.FILE, AlqanimeHosters.pixelDrainDirect(fileId), direct = true,
                        hoster = AlqanimeHosters.Hoster.PIXELDRAIN, id = fileId,
                    )
                }
            }
            AlqanimeHosters.Hoster.GOFILE -> {
                val id = AlqanimeHosters.goFileId(base) ?: return null
                Target(
                    q, TargetKind.FOLDER, "https://gofile.io/d/$id", folderKey = id,
                    hoster = AlqanimeHosters.Hoster.GOFILE, id = id,
                )
            }
            AlqanimeHosters.Hoster.ACEFILE -> {
                val id = AlqanimeHosters.aceFileId(base) ?: return null
                Target(
                    q, TargetKind.FILE, AlqanimeHosters.aceFilePlayer(id),
                    hoster = AlqanimeHosters.Hoster.ACEFILE, id = id,
                )
            }
            AlqanimeHosters.Hoster.KRAKENFILES -> {
                val id = AlqanimeHosters.krakenId(base) ?: return null
                Target(
                    q, TargetKind.FILE, AlqanimeHosters.krakenEmbed(base),
                    hoster = AlqanimeHosters.Hoster.KRAKENFILES, id = id,
                )
            }
            AlqanimeHosters.Hoster.GDRIVE -> {
                val id = AlqanimeHosters.gdriveId(base) ?: return null
                Target(
                    q, TargetKind.FILE, AlqanimeHosters.gdriveDirect(id), direct = true,
                    hoster = AlqanimeHosters.Hoster.GDRIVE, id = id,
                )
            }
            AlqanimeHosters.Hoster.MEDIAFIRE -> classifyMf(base, quality)
        }
    }

    fun hasNext(doc: Document): Boolean =
        doc.selectFirst("link[rel=next], a[rel=next], a.next.page-numbers, a.next, .pagination a.next") != null

    /** Kartu anime dari beranda, hasil cari, atau halaman advanced-search BD. */
    fun parseCards(doc: Document, baseUrl: String): List<Card> {
        val out = ArrayList<Card>()
        for (el in doc.select("article.bs")) {
            val link = el.selectFirst("a[itemprop=url][href]") ?: el.selectFirst("a[href]") ?: continue
            val path = pathOf(baseUrl, link.attr("href"))
            if (path == "/" || !el.hasClass("bs")) continue
            val typeEl = el.selectFirst(".typez, .eggtype")
            val typeRaw = typeEl?.text()?.trim().orEmpty().ifEmpty {
                typeEl?.className()?.split(' ')?.firstOrNull { it.equals("BD", true) || it.equals("Movie", true) || it.equals("TV", true) || it.equals("OVA", true) || it.equals("ONA", true) || it.equals("Special", true) }.orEmpty()
            }
            val headline = cleanTitle(el.selectFirst("h2[itemprop=headline], h2")?.text().orEmpty())
            val title = headline.ifEmpty { el.selectFirst(".ntitle")?.text()?.trim().orEmpty() }
                .ifEmpty { el.selectFirst(".eggtitle")?.text()?.trim().orEmpty() }
            if (title.isEmpty()) continue
            val statusRaw = el.selectFirst(".status")?.text()?.trim().orEmpty().ifEmpty { el.selectFirst(".bt .epx")?.text()?.trim().orEmpty() }
            val (status, _) = statusPair(statusRaw)
            val epsRaw = el.selectFirst(".eggepisode")?.text()?.trim().orEmpty().ifEmpty {
                el.selectFirst(".bt .epx")?.text()?.trim().orEmpty().takeIf { it.any(Char::isDigit) }.orEmpty()
            }
            val score = Regex("""\d+(?:[.,]\d+)?""").find(el.selectFirst(".numscore")?.text().orEmpty())
                ?.value?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it in 0.1..10.0 }
            val card = Card(
                path = path,
                title = title.replace(WS, " ").trim(),
                cover = imgUrl(el, baseUrl),
                type = normalizeType(typeRaw),
                status = status,
                eps = firstNameNumber(epsRaw)?.takeIf { it > 0 },
                score = score,
            )
            out += card
        }
        return out.distinctBy { it.path }
    }

    private data class InfoItem(val label: String, val value: String, val links: List<String>)

    private fun parseInfo(doc: Document): Map<String, InfoItem> {
        val out = HashMap<String, InfoItem>()
        for (span in doc.select(".info-content .spe > span")) {
            val b = span.selectFirst("b") ?: continue
            val label = b.text().trim().trimEnd(':').trim().lowercase(Locale.ROOT)
            if (label.isEmpty()) continue
            val clone = span.clone()
            clone.select("b").remove()
            val value = clone.text().replace(WS, " ").trim()
            val links = span.select("a[href], a").map { it.text().replace(WS, " ").trim() }.filter { it.isNotEmpty() }
            out[label] = InfoItem(label, value, links)
        }
        return out
    }

    private fun infoOf(info: Map<String, InfoItem>, vararg keys: String): InfoItem? =
        keys.firstNotNullOfOrNull { info[it] }

    /** Folder API MediaFire `folder/get_content.php`. [FolderPage.ok] false untuk result Error/JSON rusak. */
    fun parseFolderJson(text: String): FolderPage {
        val clean = text.trimStart { it == '\uFEFF' || it.isWhitespace() }
        val root = runCatching { Json.parseToJsonElement(clean) as? JsonObject }.getOrNull() ?: return FolderPage(false)
        val resp = root["response"] as? JsonObject ?: return FolderPage(false)
        val result = resp.str("result")
        if (!result.equals("Success", true)) return FolderPage(false)
        val fc = resp["folder_content"] as? JsonObject ?: return FolderPage(true)
        val morePrim = fc["more_chunks"] as? JsonPrimitive
        val more = morePrim?.booleanOrNull == true ||
            morePrim?.contentOrNull.equals("yes", true) || morePrim?.contentOrNull.equals("true", true) || morePrim?.contentOrNull == "1"
        val chunk = fc.str("chunk_number").toIntOrNull() ?: 1
        val arr = fc["files"] as? JsonArray ?: JsonArray(emptyList())
        val files = arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val name = o.str("filename")
            if (name.isEmpty()) return@mapNotNull null
            val key = o.str("quickkey")
            val links = o["links"] as? JsonObject
            val normal = links?.str("normal_download").orEmpty()
            val url = normal.ifBlank {
                if (key.isEmpty()) "" else "https://www.mediafire.com/file/$key/${URLEncoder.encode(name, "UTF-8").replace("+", "%20")}/file"
            }
            if (url.isEmpty()) return@mapNotNull null
            FolderFile(
                key = key,
                name = name,
                url = url,
                mime = o.str("mimetype"),
                size = o.str("size").toLongOrNull() ?: 0L,
            )
        }
        return FolderPage(true, files, more, chunk)
    }

    private fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

    /** Petakan file folder ke episode + kualitas. Kualitas dari nama file; bila tak ada pakai [fallbackQuality]. */
    fun mapFolderFiles(files: List<FolderFile>, fallbackQuality: String): List<MappedFile> = files.map { f ->
        val q = qualityOfName(f.name).ifEmpty { normalizeQuality(fallbackQuality) }.ifEmpty { "Direct" }
        MappedFile(f, extractEpisode(f.name), q)
    }

    /**
     * True bila halaman detail menandai rilis BD, baik lewat tipe/judul maupun nama folder/file tautan
     * (mis. `…/Alqanime_KJnY_BD_1080p`). Dipakai cadangan lintas-sumber saat kartu cari tidak memuat "BD".
     */
    fun detailIsBd(detail: Detail): Boolean =
        TitleNorm.matchesType("BD", detail.type, detail.title) ||
            TitleNorm.isBd(detail.alt) ||
            detail.episodes.any { ep ->
                ep.targets.any { t -> TitleNorm.isBd(t.url) || TitleNorm.isBd(t.id) }
            }

    /** Ambil alamat file langsung `.mp4`/`.mkv` dari HTML halaman MediaFire. */
    fun directFromHtml(html: String): String? = MediaFire.directFromHtml(html)

    private fun targetOfAnchor(baseUrl: String, href: String, quality: String): Target? {
        val abs = resolveUrl(baseUrl, href)
        return classifyLink(abs, quality)
    }

    /**
     * Klasifikasi tautan blok Batch: seperti [classifyLink] tetapi berkas arsip (.zip/.rar/.7z) TIDAK dibuang.
     * MediaFire file/folder, PixelDrain, GoFile, AceFile, Krakenfiles, dan ouo.io (OPAQUE) ikut; host diabaikan → null.
     */
    fun classifyBatchLink(raw: String, quality: String = ""): Target? {
        val u = raw.trim().let { if (it.startsWith("//")) "https:$it" else it }
        if (!u.startsWith("http://", true) && !u.startsWith("https://", true)) return null
        val uri = runCatching { URI(u) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        val path = uri.rawPath.orEmpty()
        val query = uri.rawQuery
        val base = "https://$host$path" + (query?.let { "?$it" } ?: "")
        val q = normalizeQuality(quality)
        if (AlqanimeHosters.isOuoHost(host)) return Target(q, TargetKind.OPAQUE, base)
        val hoster = AlqanimeHosters.hosterOf(base) ?: return null
        return when (hoster) {
            AlqanimeHosters.Hoster.MEDIAFIRE -> {
                if (Regex("""^download\d*\.mediafire\.com$""", RegexOption.IGNORE_CASE).matches(host)) {
                    Target(q, TargetKind.FILE, base, direct = true, hoster = hoster, id = fileNameFromUrl(base))
                } else if (path.startsWith("/folder/", true)) {
                    val key = folderKey(base)
                    if (key.isEmpty()) null else Target(q, TargetKind.FOLDER, base, folderKey = key, hoster = hoster, id = key)
                } else if (path.startsWith("/file/", true) || path.startsWith("/file_premium/", true) || path.startsWith("/download/", true) ||
                    (path.trim('/').isEmpty() && query != null)
                ) {
                    val id = mediaFireFileId(base)
                    if (id.isEmpty()) null else Target(q, TargetKind.FILE, base, hoster = hoster, id = id)
                } else null
            }
            AlqanimeHosters.Hoster.PIXELDRAIN -> {
                val listId = AlqanimeHosters.pixelDrainListId(base)
                if (listId != null) {
                    Target(q, TargetKind.FOLDER, base, folderKey = listId, hoster = hoster, id = listId)
                } else {
                    val fileId = AlqanimeHosters.pixelDrainFileId(base) ?: return null
                    Target(q, TargetKind.FILE, AlqanimeHosters.pixelDrainDirect(fileId), direct = true, hoster = hoster, id = fileId)
                }
            }
            AlqanimeHosters.Hoster.GOFILE -> {
                val id = AlqanimeHosters.goFileId(base) ?: return null
                Target(q, TargetKind.FOLDER, "https://gofile.io/d/$id", folderKey = id, hoster = hoster, id = id)
            }
            AlqanimeHosters.Hoster.ACEFILE -> {
                val id = AlqanimeHosters.aceFileId(base) ?: return null
                Target(q, TargetKind.FILE, AlqanimeHosters.aceFilePlayer(id), hoster = hoster, id = id)
            }
            AlqanimeHosters.Hoster.KRAKENFILES -> {
                val id = AlqanimeHosters.krakenId(base) ?: return null
                Target(q, TargetKind.FILE, AlqanimeHosters.krakenEmbed(base), hoster = hoster, id = id)
            }
            AlqanimeHosters.Hoster.GDRIVE -> {
                val id = AlqanimeHosters.gdriveId(base) ?: return null
                Target(q, TargetKind.FILE, AlqanimeHosters.gdriveDirect(id), direct = true, hoster = hoster, id = id)
            }
        }
    }

    /** Tautan baris blok Batch (satu baris = satu kualitas; bisa beberapa hoster). */
    private fun parseBatchBlock(block: Element, baseUrl: String): List<Target> {
        val out = ArrayList<Target>()
        for (tr in block.select("tr")) {
            val qRaw = tr.selectFirst("td.reso .res, .res")?.text()?.trim().orEmpty()
            val quality = normalizeQuality(qRaw)
            for (a in tr.select(".slink a[href], a[href]")) {
                val abs = resolveUrl(baseUrl, a.attr("href"))
                val t = classifyBatchLink(abs, quality) ?: continue
                out += t
            }
        }
        return out
    }

    private fun cleanEpisodeHeading(heading: String): String = heading.replace(WS, " ").trim()

    /** Label OVA/Special dari akhiran berpenghubung judul (mis. "Another BD + OVA" → "OVA"); null bila tak ada. */
    private fun connectorSpecialLabel(raw: String): String? {
        val m = CONNECTOR_SPECIAL_RE.find(raw.replace(WS, " ")) ?: return null
        return when (m.groupValues[1].lowercase(Locale.ROOT)) {
            "ova" -> "OVA"
            else -> "Special"
        }
    }

    private fun titleRangeCount(text: String): Int? {
        val m = RANGE_RE.find(text) ?: return null
        return m.groupValues.getOrNull(2)?.toIntOrNull()
            ?: m.groupValues.getOrNull(1)?.toIntOrNull()
            ?: return null
    }

    /** Detail seri: metadata + episode (hanya episode yang punya tautan MediaFire yang bisa diputar). */
    fun parseDetail(doc: Document, baseUrl: String, path: String): Detail {
        val h1 = doc.selectFirst("h1.entry-title")?.text()
            ?: doc.selectFirst("h1")?.text()
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content").orEmpty()
        val title = cleanTitle(h1)
        val alt = doc.selectFirst("span.alter")?.text()?.replace(WS, " ")?.trim().orEmpty()
        val coverRaw = doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim().orEmpty()
            .ifEmpty { doc.selectFirst("meta[name=twitter:image]")?.attr("content")?.trim().orEmpty() }
        val cover = if (coverRaw.isNotEmpty()) resolveUrl(baseUrl, coverRaw) else {
            val img = doc.selectFirst(".thumb img, .info-left img, img.wp-post-image")
            if (img != null) {
                val raw = listOf("data-lazy-src", "data-src", "data-original", "src")
                    .map { img.attr(it).trim() }
                    .firstOrNull { it.isNotEmpty() && !it.startsWith("data:", true) }
                    .orEmpty()
                resolveUrl(baseUrl, raw)
            } else ""
        }
        val info = parseInfo(doc)
        val statusRaw = infoOf(info, "status")?.value.orEmpty()
        val (status, airing) = statusPair(statusRaw)
        val type = normalizeType(infoOf(info, "tipe", "type")?.value.orEmpty())
        val year = Regex("""\b(19|20)\d{2}\b""").find(infoOf(info, "dirilis", "rilis", "year", "released")?.value.orEmpty())
            ?.value?.toIntOrNull()
        val season = infoOf(info, "musim", "season")?.value.orEmpty()
            .lowercase(Locale.ROOT).split(' ').firstOrNull().orEmpty()
            .takeIf { it == "winter" || it == "spring" || it == "summer" || it == "fall" }.orEmpty()
        val duration = infoOf(info, "durasi", "duration")?.value.orEmpty()
        val studioItem = infoOf(info, "studio", "studios")
        val studios = (studioItem?.links?.takeIf { it.isNotEmpty() } ?: studioItem?.value.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() })
            .distinct()
        val genres = doc.select(".genxed a").map { it.text().trim() }.filter { it.isNotEmpty() }.distinct()
        val synBlock = doc.selectFirst(".entry-content[itemprop=description]") ?: doc.selectFirst(".entry-content")
        val synopsis = synBlock?.let { block ->
            val ps = block.select("p").map { it.text().trim() }.filter { it.isNotEmpty() }
            if (ps.isNotEmpty()) ps.joinToString("\n\n") else block.text().trim()
        }.orEmpty()
        val scoreRaw = doc.selectFirst("meta[itemprop=ratingValue]")?.attr("content").orEmpty()
            .ifBlank { doc.selectFirst(".numscore")?.text().orEmpty() }
            .ifBlank { doc.selectFirst(".rating strong")?.text().orEmpty() }
        val score = Regex("""\d+(?:[.,]\d+)?""").find(scoreRaw)?.value?.replace(',', '.')?.toDoubleOrNull()
            ?.takeIf { it in 0.1..10.0 }
        val episodeCount = Regex("""\d+""").find(infoOf(info, "episode", "total episode", "total episodes")?.value.orEmpty())
            ?.value?.toIntOrNull()?.takeIf { it > 0 }

        val explicit = LinkedHashMap<String, MutableList<Target>>()
        val explicitNum = LinkedHashMap<String, Int>()
        val explicitEnd = HashMap<String, Boolean>()
        val explicitHeading = HashMap<String, String>()
        val rangeContainers = ArrayList<Target>()
        val rangeFiles = LinkedHashMap<String, MutableList<Target>>()
        val rangeFileNum = LinkedHashMap<String, Int>()
        val unscopedRangeFiles = ArrayList<Target>()
        val specialBlocks = ArrayList<Pair<String, List<Target>>>()
        val batchTargets = ArrayList<Target>()
        val batchDedupe = HashSet<String>()
        var rangeHeading = ""
        var connectorSpecial = connectorSpecialLabel(h1)

        for (block in doc.select("div.soraddl")) {
            val heading = cleanEpisodeHeading(block.selectFirst(".sorattl h3, h3")?.text().orEmpty())
            if (heading.contains("batch", true)) {
                if (connectorSpecial == null) connectorSpecial = connectorSpecialLabel(heading)
                for (t in parseBatchBlock(block, baseUrl)) {
                    if (batchDedupe.add("${t.kind}|${t.hoster}|${t.url}|${t.quality}|${t.direct}|${t.folderKey}")) batchTargets += t
                }
                continue
            }
            val rangeHeadingMatch = heading.isBlank() || heading.contains("per episode", true) || RANGE_HEADING_RE.containsMatchIn(heading)
            val special = !rangeHeadingMatch && SPECIAL_HEADING_RE.containsMatchIn(heading)
            val epNo = if (rangeHeadingMatch || special) null else EP_HEADING_RE.find(heading)?.groupValues?.get(1)?.let { normalizeEpisodeNo(it) }
            val epNum = epNo?.substringBefore('.')?.toIntOrNull()
            val perEpisode = rangeHeadingMatch || (epNo == null && !special)
            val isEnd = !perEpisode && !special && END_MARKER.containsMatchIn(heading)
            if (perEpisode && heading.isNotBlank() && rangeHeading.isEmpty()) rangeHeading = heading
            val blockTargets = ArrayList<Target>()
            for (tr in block.select("tr")) {
                if (tr.text().contains("batch", true)) continue
                val qRaw = tr.selectFirst("td.reso .res, .res")?.text()?.trim().orEmpty()
                val quality = normalizeQuality(qRaw)
                for (a in tr.select(".slink a[href], a[href]")) {
                    val target = targetOfAnchor(baseUrl, a.attr("href"), quality) ?: continue
                    blockTargets += target
                }
            }
            if (blockTargets.isEmpty()) continue
            when {
                perEpisode -> {
                    for (target in blockTargets) {
                        val fname = if (target.kind == TargetKind.FILE) fileNameFromUrl(target.url) else ""
                        val hasMediaExt = fname.substringAfterLast('.', "").lowercase(Locale.ROOT) in setOf("mp4", "mkv", "webm", "m3u8")
                        val epFromName = if (target.kind == TargetKind.FILE &&
                            (target.hoster == AlqanimeHosters.Hoster.MEDIAFIRE || hasMediaExt)
                        ) extractEpisode(fname) else null
                        if (epFromName != null) {
                            val no = epFromName.toString()
                            rangeFiles.getOrPut(no) { ArrayList() } += target
                            rangeFileNum[no] = epFromName
                        } else if (target.kind == TargetKind.FILE) {
                            unscopedRangeFiles += target
                        } else {
                            rangeContainers += target
                        }
                    }
                }
                special -> specialBlocks += heading to blockTargets
                else -> if (epNo != null && epNum != null) {
                    explicit.getOrPut(epNo) { ArrayList() } += blockTargets
                    explicitNum[epNo] = epNum
                    if (isEnd) explicitEnd[epNo] = true
                    if (heading.isNotEmpty() && !explicitHeading.containsKey(epNo)) explicitHeading[epNo] = heading
                } else {
                    rangeContainers += blockTargets
                }
            }
        }

        fun dedupeTargets(list: List<Target>): List<Target> =
            list.distinctBy { "${it.kind}|${it.hoster}|${it.url}|${it.quality}|${it.direct}|${it.folderKey}" }

        class EpAcc(val number: Int, val noText: String) {
            val targets = ArrayList<Target>()
            var label = ""
            var special = false
            var end = false
            var range = false
            var heading = ""
        }

        val acc = LinkedHashMap<String, EpAcc>()
        for ((no, list) in explicit) {
            val cleaned = dedupeTargets(list)
            if (cleaned.isEmpty()) continue
            val num = explicitNum[no] ?: no.toIntOrNull() ?: 1
            val a = EpAcc(num, no)
            a.targets += cleaned
            a.end = explicitEnd[no] == true
            a.heading = explicitHeading[no].orEmpty()
            if (a.end) a.label = "Episode $num [END]"
            acc[no] = a
        }

        val rangeClean = dedupeTargets(rangeContainers)
        val maxRangeFileNum = rangeFileNum.values.maxOrNull() ?: 0
        val rangeCount = (episodeCount ?: titleRangeCount(h1) ?: titleRangeCount(rangeHeading) ?: maxOf(1, maxRangeFileNum))
            .coerceAtLeast(1)
        val hadExplicit = acc.isNotEmpty()
        if (rangeClean.isNotEmpty()) {
            if (hadExplicit) {
                for (a in acc.values) {
                    a.targets += rangeClean
                    a.range = true
                }
            } else {
                for (i in 1..rangeCount) {
                    val a = EpAcc(i, i.toString())
                    a.range = true
                    a.heading = rangeHeading
                    a.targets += rangeClean
                    acc[i.toString()] = a
                }
            }
        }
        for ((no, list) in rangeFiles) {
            val cleaned = dedupeTargets(list)
            if (cleaned.isEmpty()) continue
            val num = rangeFileNum[no] ?: no.toIntOrNull() ?: 1
            val existing = acc[no]
            if (existing != null) {
                existing.targets += cleaned
                existing.range = true
                if (existing.heading.isEmpty()) existing.heading = rangeHeading
            } else {
                val a = EpAcc(num, no)
                a.targets += cleaned
                a.range = true
                a.heading = rangeHeading
                acc[no] = a
            }
        }
        val unscopedClean = dedupeTargets(unscopedRangeFiles)
        if (unscopedClean.isNotEmpty() && !hadExplicit && acc.isEmpty() && rangeCount == 1) {
            val a = EpAcc(1, "1")
            a.range = true
            a.heading = rangeHeading
            a.targets += unscopedClean
            acc["1"] = a
        }

        val maxNormal = acc.values.maxOfOrNull { it.number } ?: 0
        var nextSpecial = maxNormal
        for ((heading, list) in specialBlocks) {
            val cleaned = dedupeTargets(list)
            if (cleaned.isEmpty()) continue
            nextSpecial++
            val no = nextSpecial.toString()
            val a = EpAcc(nextSpecial, no)
            a.special = true
            a.label = heading
            a.heading = heading
            a.end = END_MARKER.containsMatchIn(heading)
            a.targets += cleaned
            acc[no] = a
        }

        // Judul "… + OVA / + Special" tanpa blok khusus tersendiri: episode bonus memakai tautan Per Episode yang ada
        val suffixLabel = connectorSpecial
        if (suffixLabel != null && acc.values.none { it.special }) {
            val suffixTargets = if (rangeClean.isNotEmpty()) rangeClean else dedupeTargets(rangeFiles.values.flatten() + unscopedRangeFiles)
            if (suffixTargets.isNotEmpty()) {
                val nextNo = (acc.values.maxOfOrNull { it.number } ?: 0) + 1
                val a = EpAcc(nextNo, suffixLabel)
                a.special = true
                a.label = suffixLabel
                a.heading = suffixLabel
                a.targets += suffixTargets
                acc["special:$suffixLabel"] = a
            }
        }

        val episodes = acc.values
            .map { a ->
                Episode(
                    number = a.number,
                    noText = a.noText,
                    targets = dedupeTargets(a.targets),
                    label = a.label,
                    special = a.special,
                    end = a.end,
                    range = a.range,
                    heading = a.heading,
                )
            }
            .filter { it.targets.isNotEmpty() }
            .sortedWith(compareBy({ it.number }, { it.noText.toDoubleOrNull() ?: it.number.toDouble() }))

        return Detail(
            path = path,
            title = title,
            alt = alt,
            cover = cover,
            synopsis = synopsis,
            genres = genres,
            status = status,
            airing = airing,
            type = type,
            year = year,
            season = season,
            duration = duration,
            studios = studios,
            score = score,
            episodeCount = episodeCount,
            episodes = episodes,
            batch = batchTargets,
        )
    }
}
