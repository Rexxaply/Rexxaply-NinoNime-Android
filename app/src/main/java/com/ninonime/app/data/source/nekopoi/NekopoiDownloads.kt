package com.ninonime.app.data.source.nekopoi

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Tautan unduhan Pixeldrain dari halaman episode Nekopoi.
 *
 * Tema Nekopoi kini membungkus tautan Pixeldrain dengan shortlink `ouo.io` (teks tautan "Pixeldrain");
 * post lama masih memakai tautan `pixeldrain.com` langsung. Baris unduhan = `div.nk-download-row`:
 * `.nk-download-name` (membawa resolusi, mis. `[4K]` / `[1080p]`) + `.nk-download-links a[href]`.
 * Host lain (Mp4Upload, GoFile, Buzz, Mirror) diabaikan.
 */
object NekopoiDownloads {
    /** [directId] = id Pixeldrain langsung; [ouoUrl] = tautan ouo berlabel Pixeldrain yang perlu di-bypass. */
    data class Link(val quality: String, val directId: String? = null, val ouoUrl: String? = null)

    private val PIXELDRAIN_RE = Regex("""pixeldrain\.com/(?:u|api/file)/([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE)
    private val PIXEL_LABEL_RE = Regex("""pixel\s*drain""", RegexOption.IGNORE_CASE)
    private val QUALITY_RE = Regex("""\[(2160|1440|1080|720|480|360|240)[Pp]\]""", RegexOption.IGNORE_CASE)
    private val FOUR_K_RE = Regex("""(?:^|[^A-Za-z0-9])4K(?:[^A-Za-z0-9]|$)""", RegexOption.IGNORE_CASE)

    /** Id Pixeldrain dari URL `/u/{id}` atau `/api/file/{id}`; null bila bukan tautan Pixeldrain. */
    fun pixelDrainId(url: String): String? =
        PIXELDRAIN_RE.find(url)?.groupValues?.getOrNull(1)

    /** "1080p" / "4K" / "Direct" dari nama baris unduhan. */
    fun qualityOf(rowName: String): String {
        QUALITY_RE.find(rowName)?.groupValues?.getOrNull(1)?.let { return "${it}p" }
        return if (FOUR_K_RE.containsMatchIn(rowName)) "4K" else "Direct"
    }

    fun parse(doc: Document): List<Link> {
        val out = ArrayList<Link>()
        val seen = HashSet<String>()

        fun add(link: Link) {
            val key = link.ouoUrl ?: link.directId?.let { "pd:$it" } ?: return
            if (seen.add(key)) out += link
        }

        fun addAnchor(a: Element, quality: String) {
            val href = a.absUrl("href").ifEmpty { a.attr("href") }.trim()
            if (href.isEmpty()) return
            val directId = pixelDrainId(href)
            if (directId != null) {
                add(Link(quality, directId = directId))
                return
            }
            if (OuoBypass.parse(href) == null) return
            val label = listOf(a.text(), a.attr("title"), a.attr("aria-label")).joinToString(" ")
            if (PIXEL_LABEL_RE.containsMatchIn(label)) add(Link(quality, ouoUrl = href))
        }

        val rows = doc.select("div.nk-download-row")
        if (rows.isNotEmpty()) {
            for (row in rows) {
                val name = row.selectFirst(".nk-download-name")?.text().orEmpty()
                val quality = qualityOf(name)
                for (a in row.select("a[href]")) addAnchor(a, quality)
            }
        }
        if (out.isEmpty()) {
            // Tema lama: tautan di luar baris .nk-download-row atau a[href*=pixeldrain] langsung.
            val anchors = doc.select("div.nk-download-section a[href], a[href*=pixeldrain]")
            for (a in anchors) {
                val row = a.parents().firstOrNull { it.hasClass("nk-download-row") }
                val name = row?.selectFirst(".nk-download-name")?.text().orEmpty()
                addAnchor(a, qualityOf(name))
            }
        }
        return out
    }
}
