package com.ninonime.app.data.source.alqanime

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.URI
import java.net.URLEncoder
import java.util.Locale

private val HOSTER_ARCHIVE_EXT = setOf("zip", "rar", "7z", "tar", "gz")
private val HOSTER_OUO_HOSTS = listOf("ouo.io", "ouo.press")
private val HOSTER_IGNORED_HOSTS = listOf(
    "archivd.com", "archivd.net", "archivd.io",
    "terabox.com", "1024terabox.com", "terabox.app",
    "mega.nz", "mega.co.nz", "mega.io",
)
private val MEDIA_URL_RE = Regex(
    """(?i)(https?:)?//[^\s"'<>\\)]+?\.(?:mp4|m3u8|mkv|webm)(?:\?[^\s"'<>\\)]*)?""",
)
private val REL_MEDIA_URL_RE = Regex(
    """(?i)(?<![:/\w])(/[^\s"'<>\\)]+?\.(?:mp4|m3u8|mkv|webm)(?:\?[^\s"'<>\\)]*)?)""",
)
private val ARCHIVE_URL_RE = Regex(
    """(?i)(https?:)?//[^\s"'<>\\)]+?\.(?:zip|rar|7z)(?:\?[^\s"'<>\\)]*)?""",
)
private val HOSTER_EXT_RE = Regex("""\.([a-z0-9]{2,4})$""")

/**
 * Logika murni hoster Alqanime: prioritas, pengenalan tautan, dan pembaca balasan JSON/HTML (PixelDrain, GoFile,
 * AceFile, Krakenfiles). Tanpa API Android/jaringan sehingga dipakai HP, PC, dan diuji di jvm-tests.
 */
object AlqanimeHosters {
    const val SERVER_NAME = "NinoNime 5"

    /** Prioritas hoster stream: MediaFire → PixelDrain → GoFile → AceFile → Krakenfiles → Google Drive. */
    enum class Hoster(val label: String, val priority: Int) {
        MEDIAFIRE("MediaFire", 0),
        PIXELDRAIN("PixelDrain", 1),
        GOFILE("GoFile", 2),
        ACEFILE("AceFile", 3),
        KRAKENFILES("Krakenfiles", 4),
        GDRIVE("Google Drive", 5),
    }

    /** Prioritas unduhan arsip Batch Offline: MediaFire → PixelDrain → GoFile → Krakenfiles → Google Drive → AceFile. */
    fun batchPriority(hoster: Hoster): Int = when (hoster) {
        Hoster.MEDIAFIRE -> 0
        Hoster.PIXELDRAIN -> 1
        Hoster.GOFILE -> 2
        Hoster.KRAKENFILES -> 3
        Hoster.GDRIVE -> 4
        Hoster.ACEFILE -> 5
    }

    /** UA desktop untuk Google Drive: `drive.usercontent.google.com` menolak UA mobile / permintaan tanpa `confirm=t`. */
    const val DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    val gdriveHeaders: Map<String, String> = mapOf("User-Agent" to DESKTOP_UA)

    /** Satu berkas di dalam folder/list hoster. [url] sudah siap dipakai (mis. Pixeldrain `/api/file/{id}`). */
    data class RemoteFile(
        val name: String,
        val url: String,
        val id: String = "",
        val mime: String = "",
        val size: Long = 0L,
    )

    private val ARCHIVE_EXT = HOSTER_ARCHIVE_EXT
    private val OUO_HOSTS = HOSTER_OUO_HOSTS
    private val IGNORED_HOSTS = HOSTER_IGNORED_HOSTS
    private val EXT_RE = HOSTER_EXT_RE

    fun hostOf(raw: String): String? {
        val u = raw.trim().let { if (it.startsWith("//")) "https:$it" else it }
        return runCatching { URI(u).host?.lowercase(Locale.ROOT) }.getOrNull()?.removePrefix("www.")
    }

    fun bareHost(raw: String): String = hostOf(raw).orEmpty()

    private fun hostIs(host: String, domain: String): Boolean = host == domain || host.endsWith(".$domain")

    fun isOuo(raw: String): Boolean {
        val h = bareHost(raw)
        return OUO_HOSTS.any { hostIs(h, it) }
    }

    fun isOuoHost(host: String): Boolean {
        val h = host.lowercase(Locale.ROOT).removePrefix("www.")
        return OUO_HOSTS.any { hostIs(h, it) }
    }

    fun isIgnoredHost(host: String): Boolean {
        val h = host.lowercase(Locale.ROOT).removePrefix("www.")
        return IGNORED_HOSTS.any { hostIs(h, it) }
    }

    fun hosterOf(raw: String): Hoster? {
        val h = bareHost(raw)
        if (h.isEmpty()) return null
        return when {
            hostIs(h, "mediafire.com") -> Hoster.MEDIAFIRE
            hostIs(h, "pixeldrain.com") || hostIs(h, "pixeldrain.dev") -> Hoster.PIXELDRAIN
            hostIs(h, "gofile.io") -> Hoster.GOFILE
            hostIs(h, "acefile.co") || hostIs(h, "acefile.com") -> Hoster.ACEFILE
            hostIs(h, "krakenfiles.com") -> Hoster.KRAKENFILES
            hostIs(h, "drive.google.com") || hostIs(h, "drive.usercontent.google.com") || hostIs(h, "docs.google.com") -> Hoster.GDRIVE
            else -> null
        }
    }

    fun isArchiveName(name: String): Boolean {
        val clean = name.trim().substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
        if (clean.isEmpty()) return false
        val ext = EXT_RE.find(clean)?.groupValues?.getOrNull(1).orEmpty()
        if (ext in ARCHIVE_EXT) return true
        val slug = clean.trimEnd('/').substringAfterLast('/')
        if (slug.endsWith("-zip") || slug.endsWith("-rar") || slug.endsWith("-7z") || slug.endsWith("-7zip")) return true
        return slug.contains(".zip") || slug.contains(".rar") || slug.contains(".7z")
    }

    fun isArchiveUrl(raw: String): Boolean {
        val u = raw.trim()
        val path = runCatching { URI(if (u.startsWith("//")) "https:$u" else u).rawPath.orEmpty() }.getOrDefault("")
        return isArchiveName(path.substringAfterLast('/')) || isArchiveName(path)
    }

    private fun segments(url: String): List<String> {
        val u = url.trim().let { if (it.startsWith("//")) "https:$it" else it }
        val path = runCatching { URI(u).rawPath.orEmpty() }.getOrDefault("")
        return path.split('/').map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun mediaFireFolderKey(raw: String): String? {
        val seg = segments(raw)
        val at = seg.indexOfFirst { it.equals("folder", true) }
        if (at >= 0 && seg.size > at + 1) return seg[at + 1]
        val q = Regex("""(?:folderkey|folder_key)=([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE).find(raw)
        return q?.groupValues?.getOrNull(1)
    }

    fun pixelDrainListId(raw: String): String? {
        val seg = segments(raw)
        val at = seg.indexOfFirst { it.equals("l", true) || it.equals("list", true) }
        if (at >= 0 && seg.size > at + 1) return seg[at + 1]
        return null
    }

    fun pixelDrainFileId(raw: String): String? {
        val seg = segments(raw)
        val apiFile = seg.indexOfFirst { it.equals("api", true) }
        if (apiFile >= 0 && seg.size > apiFile + 2 && seg[apiFile + 1].equals("file", true)) return seg[apiFile + 2]
        val at = seg.indexOfFirst { it.equals("u", true) || it.equals("file", true) }
        if (at >= 0 && seg.size > at + 1) return seg[at + 1]
        return null
    }

    fun pixelDrainDirect(id: String): String = "https://pixeldrain.com/api/file/${id.trim()}"

    fun goFileId(raw: String): String? {
        val seg = segments(raw)
        val at = seg.indexOfFirst { it.equals("d", true) || it.equals("file", true) }
        if (at >= 0 && seg.size > at + 1) return seg[at + 1]
        return null
    }

    fun aceFileId(raw: String): String? {
        val seg = segments(raw)
        val at = seg.indexOfFirst { it.equals("f", true) || it.equals("player", true) || it.equals("embed", true) || it.equals("file", true) }
        if (at >= 0 && seg.size > at + 1) return seg[at + 1]
        return null
    }

    fun aceFilePlayer(id: String): String = "https://acefile.co/player/${id.trim()}"

    fun krakenId(raw: String): String? {
        val seg = segments(raw)
        val at = seg.indexOfFirst {
            it.equals("view", true) || it.equals("embed", true) || it.equals("embed-video", true) ||
                it.equals("e", true) || it.equals("file", true)
        }
        if (at >= 0 && seg.size > at + 1) return seg[at + 1]
        return null
    }

    fun krakenEmbed(raw: String): String {
        val id = krakenId(raw)
        return if (id != null) "https://krakenfiles.com/embed-video/$id" else raw.trim().let { if (it.startsWith("//")) "https:$it" else it }
    }

    /**
     * Id berkas Google Drive dari beberapa bentuk tautan Kusonime: `drive.google.com/uc?export=download&id=...`,
     * `drive.usercontent.google.com/download?id=...&export=download&authuser=0`, dan `drive.google.com/file/d/<id>/view`.
     */
    fun gdriveId(raw: String): String? {
        val u = raw.trim().let { if (it.startsWith("//")) "https:$it" else it }
        val uri = runCatching { URI(u) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.ROOT)?.removePrefix("www.") ?: return null
        val driveHost = hostIs(host, "drive.google.com") || hostIs(host, "drive.usercontent.google.com") || hostIs(host, "docs.google.com")
        if (!driveHost) return null
        Regex("""(?:^|[?&])id=([A-Za-z0-9_-]+)""").find(uri.rawQuery.orEmpty())?.groupValues?.getOrNull(1)?.let { return it }
        val seg = uri.rawPath.orEmpty().split('/').filter { it.isNotEmpty() }
        val at = seg.indexOfFirst { it.equals("d", true) }
        if (at >= 0 && seg.size > at + 1) return seg[at + 1]
        return null
    }

    /** Alamat unduh langsung Google Drive yang lolos halaman peringatan virus (`confirm=t`). */
    fun gdriveDirect(id: String): String =
        "https://drive.usercontent.google.com/download?id=${id.trim()}&export=download&confirm=t"

    /**
     * Id berkas Google Drive dari data `DUAR` halaman AceFile (`"code":"<base64>"` di JS terpaket).
     * Kode base64 itu berisi id Google Drive tempat AceFile mengalihkan unduhan (termasuk arsip batch & subtitle).
     */
    fun aceFileDriveId(text: String): String? {
        if (text.isBlank()) return null
        val m = Regex(""""code"\s*:\s*"([A-Za-z0-9+/=_-]+)"""").find(text) ?: return null
        val raw = m.groupValues[1]
        val decoded = runCatching { String(java.util.Base64.getDecoder().decode(raw), Charsets.UTF_8).trim() }.getOrNull() ?: return null
        return decoded.takeIf { it.matches(Regex("""[A-Za-z0-9_-]{10,}""")) }
    }

    /** Nama berkas asli dari halaman AceFile (`var filename="..."`); kosong bila tidak ditemukan. */
    fun aceFileFileName(text: String): String {
        val m = Regex("""var\s+filename\s*=\s*"([^"]+)"""").find(text) ?: return ""
        return m.groupValues[1].replace("\\/", "/").replace("\\", "").substringAfterLast('/').trim()
    }

    /** Tautan pengalihan `/service/redirect/...` di halaman AceFile (menuju Google Drive); null bila tidak ada. */
    fun aceFileRedirect(text: String): String? {
        val clean = text.replace("\\/", "/")
        val m = Regex("""/service/redirect/[A-Za-z0-9/_-]+""").find(clean) ?: return null
        return "https://acefile.co${m.value}"
    }

    fun isHlsUrl(raw: String): Boolean = raw.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT).endsWith(".m3u8")
}

/** Pembaca JSON/HTML hoster. Dipisah agar [AlqanimeHosters] tetap ringkas. */
private fun JsonObject.str(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

private fun JsonObject.long(key: String): Long = str(key).toLongOrNull() ?: (this[key] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: 0L

private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

private fun JsonElement?.asObjects(): List<JsonObject> = when (this) {
    is JsonArray -> mapNotNull { it as? JsonObject }
    is JsonObject -> listOf(this)
    else -> emptyList()
}

private fun JsonObject.childrenObjects(): List<JsonObject> {
    val c = this["children"] ?: return emptyList()
    return when (c) {
        is JsonArray -> c.mapNotNull { it as? JsonObject }
        is JsonObject -> c.values.mapNotNull { it as? JsonObject }
        else -> emptyList()
    }
}

/** Daftar file dari API PixelDrain `/api/list/{id}` (JSON). */
fun parsePixelDrainList(text: String): List<AlqanimeHosters.RemoteFile> {
    val root = runCatching { Json.parseToJsonElement(text.trimStart { it == '\uFEFF' || it.isWhitespace() }) }.getOrNull()
        ?: return emptyList()
    val candidates = ArrayList<JsonObject>()
    when (root) {
        is JsonArray -> candidates += root.asObjects()
        is JsonObject -> {
            root["files"]?.let { candidates += it.asObjects() }
            root.obj("data")?.let { d ->
                d["files"]?.let { candidates += it.asObjects() }
                if (candidates.isEmpty() && d.containsKey("id") && !d.containsKey("children")) candidates += d
            }
        }
        else -> {}
    }
    val out = ArrayList<AlqanimeHosters.RemoteFile>()
    for (o in candidates) {
        val id = o.str("id").ifEmpty { o.str("file_id") }
        val name = o.str("name").ifEmpty { o.str("filename") }.ifEmpty { id }
        if (id.isEmpty() && name.isEmpty()) continue
        val direct = o.str("url").ifEmpty { o.str("download").ifEmpty { if (id.isNotEmpty()) AlqanimeHosters.pixelDrainDirect(id) else "" } }
        if (direct.isEmpty()) continue
        out += AlqanimeHosters.RemoteFile(name = name, url = direct, id = id, mime = o.str("mime_type").ifEmpty { o.str("mimetype") }, size = o.long("size"))
    }
    return out
}

/** Token tamu GoFile dari `POST https://api.gofile.io/accounts` (`data.token` atau `token`). */
fun parseGoFileToken(text: String): String? {
    val root = runCatching { Json.parseToJsonElement(text.trim()) as? JsonObject }.getOrNull() ?: return null
    return root.obj("data")?.str("token")?.takeIf { it.isNotBlank() } ?: root.str("token").takeIf { it.isNotBlank() }
}

/** Daftar file dari `GET https://api.gofile.io/contents/{id}` (children objek/array atau data file tunggal). */
fun parseGoFileContents(text: String): List<AlqanimeHosters.RemoteFile> {
    val root = runCatching { Json.parseToJsonElement(text.trimStart { it == '\uFEFF' || it.isWhitespace() }) }.getOrNull()
        ?: return emptyList()
    val dataEl = (root as? JsonObject)?.get("data") ?: root
    val out = ArrayList<AlqanimeHosters.RemoteFile>()
    fun add(o: JsonObject) {
        val id = o.str("id")
        val name = o.str("name").ifEmpty { o.str("filename") }.ifEmpty { id }
        val type = o.str("type").lowercase(Locale.ROOT)
        val link = o.str("link").ifEmpty { o.str("directLink").ifEmpty { o.str("direct_link").ifEmpty { o.str("downloadPage") } } }
        if (link.isEmpty() && !(type == "file" || o.containsKey("name") || o.containsKey("filename"))) return
        val url = link.ifEmpty {
            if (id.isEmpty()) "" else "https://store.gofile.io/download/$id/${URLEncoder.encode(name, "UTF-8").replace("+", "%20")}"
        }
        if (url.isEmpty() || (name.isEmpty() && id.isEmpty())) return
        out += AlqanimeHosters.RemoteFile(
            name = name,
            url = url,
            id = id,
            mime = o.str("mimetype").ifEmpty { o.str("mimeType") },
            size = o.long("size"),
        )
    }
    val dataObj = dataEl as? JsonObject
    if (dataObj != null) {
        val children = dataObj.childrenObjects()
        if (children.isNotEmpty()) children.forEach(::add)
        else add(dataObj)
    } else {
        (dataEl as? JsonArray)?.forEach { o -> (o as? JsonObject)?.let(::add) }
    }
    return out
}

private fun extractMediaUrl(text: String): String? {
    if (text.isBlank()) return null
    val clean = text.replace("\\/", "/").replace("\\u002F", "/").replace("\\u002f", "/").replace("&amp;", "&")
    val m = MEDIA_URL_RE.find(clean) ?: return null
    val raw = m.value
    return if (raw.startsWith("//")) "https:$raw" else raw
}

/** Alamat media langsung (.mp4/.m3u8/.mkv/.webm) dari HTML/JS halaman pemutar AceFile (termasuk JS terpaket). */
fun extractAceDirect(html: String): String? = extractMediaUrl(html)

/** Alamat media langsung dari HTML/JS halaman Krakenfiles. */
fun extractKrakenDirect(html: String): String? = extractMediaUrl(html)

/** URL media relatif (`/path/video.mp4`) dari halaman pemutar; dipakai bila regex absolut tidak menemukan. */
fun extractRelativeMediaUrl(html: String): String? {
    val clean = html.replace("\\/", "/").replace("\\u002F", "/").replace("\\u002f", "/").replace("&amp;", "&")
    return REL_MEDIA_URL_RE.find(clean)?.groupValues?.getOrNull(1)
}

/** Alamat arsip (.zip/.rar/.7z) langsung dari HTML/JS halaman hoster (AceFile/Krakenfiles) untuk Batch Offline. */
fun extractArchiveDirect(html: String): String? {
    if (html.isBlank()) return null
    val clean = html.replace("\\/", "/").replace("\\u002F", "/").replace("\\u002f", "/").replace("&amp;", "&")
    val raw = ARCHIVE_URL_RE.find(clean)?.value ?: return null
    return if (raw.startsWith("//")) "https:$raw" else raw
}
