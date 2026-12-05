package com.ninonime.app.data.source.samehadaku

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URI
import java.net.URLDecoder
import java.util.Locale

/**
 * Pembantu MediaFire untuk [SamehadakuSource]: membaca tautan MediaFire dari blok unduhan halaman episode/movie dan
 * mengambil alamat file langsung (`https://download*.mediafire.com/...`) dari halaman MediaFire-nya.
 * Murni Jsoup + Kotlin (tanpa jaringan, tanpa API Android) supaya mudah diuji; pengambilan halaman dilakukan [SamehadakuSource].
 */
internal object MediaFire {
    /** Tautan MediaFire dari blok unduhan. [url] = halaman MediaFire (atau alamat file langsung bila [direct]); [res] mis. "720p", kosong bila tak diketahui. */
    data class Link(val url: String, val direct: Boolean, val res: String, val mkv: Boolean, val hevc: Boolean)

    /** Hasil ekstraksi: [url] alamat file langsung, [name] nama file, [quality] label untuk daftar resolusi (mis. "720p x265"). */
    data class Resolved(val url: String, val name: String, val quality: String)

    // tanpa \b: nama file memakai garis bawah (Film_1080p_x265.mkv) dan "_" dianggap huruf oleh \b
    private val RES_RE = Regex("""(?<![0-9])(2160p|1440p|1080p|720p|480p|360p|240p)(?![A-Za-z0-9])""", RegexOption.IGNORE_CASE)
    private val HEVC_RE = Regex("""x\.?265|hevc|h[._ -]?265""", RegexOption.IGNORE_CASE)
    private val ARCHIVE_HINT_RE = Regex("""\(\s*(?:rar|zip|7z|7zip)\s*\)""", RegexOption.IGNORE_CASE)
    private val DIRECT_RE = Regex("""^https?://download\d*\.mediafire\.com/\S+$""", RegexOption.IGNORE_CASE)
    private val RAW_DIRECT_RE = Regex("""https?://download\d*\.mediafire\.com/[^"'\s<>\\]+""", RegexOption.IGNORE_CASE)
    private val KEY_QUERY_RE = Regex("""^[A-Za-z0-9]{6,24}""")
    private val ACCEPT_EXT = setOf("mp4", "mkv")

    private val ARCHIVE_EXT = setOf("rar", "zip", "7z", "tar", "gz")

    /** Ekstensi dari slug path `/file/{id}/{nama.ext}/file` (huruf kecil, di-decode); kosong bila tidak ada / bukan bentuk itu. */
    internal fun slugExt(href: String): String {
        val path = runCatching { URI(href.trim()).rawPath.orEmpty() }.getOrDefault("")
        val seg = path.split('/').filter { it.isNotEmpty() }
        val name = if (seg.size >= 3 && (seg[0] == "file" || seg[0] == "file_premium" || seg[0] == "download")) seg[2] else return ""
        val dec = runCatching { URLDecoder.decode(name, "UTF-8") }.getOrDefault(name)
        return dec.substringAfterLast('.', "").lowercase(Locale.ROOT).takeIf { it.length in 2..4 && it.all { c -> c.isLetterOrDigit() } }.orEmpty()
    }

    /** Label baris (`<strong>`) -> resolusi: FULLHD/MP4HD dll. diterjemahkan; kosong bila tidak dikenali. */
    fun resolutionOf(label: String): String {
        val t = label.trim().uppercase(Locale.ROOT)
        return when (t) {
            "FULLHD", "FULL HD", "FHD" -> "1080p"
            "MP4HD", "HD" -> "720p"
            "4K" -> "2160p"
            else -> RES_RE.find(t)?.groupValues?.get(1)?.lowercase(Locale.ROOT).orEmpty()
        }
    }

    /**
     * Menilai satu `href`. Hanya `mediafire.com` yang diterima: tautan yang dibungkus shortener / safelink (ouo.io, dll.) dan folder
     * dilewati. Mengembalikan (alamat, langsung?) atau null.
     */
    fun classify(href: String): Pair<String, Boolean>? {
        val u = runCatching { URI(href.trim()) }.getOrNull() ?: return null
        val scheme = u.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return null
        val host = u.host?.lowercase(Locale.ROOT) ?: return null
        if (host != "mediafire.com" && !host.endsWith(".mediafire.com")) return null
        val path = u.rawPath.orEmpty()
        val https = "https://$host$path" + (u.rawQuery?.let { "?$it" } ?: "")
        // file langsung (download123.mediafire.com/...)
        if (Regex("""download\d*\.mediafire\.com""").matches(host)) return DIRECT_RE.takeIf { it.matches(https) }?.let { https to true }
        if (path.startsWith("/folder/")) return null
        return when {
            path.startsWith("/file/") || path.startsWith("/file_premium/") || path.startsWith("/download/") -> https to false
            (path.isEmpty() || path == "/") && u.rawQuery != null && KEY_QUERY_RE.containsMatchIn(u.rawQuery) -> https to false   // mediafire.com/?quickkey
            else -> null
        }
    }

    /** Tautan bercoret (dicoret situs = sudah mati) dilewati. */
    private fun struck(a: Element): Boolean = a.parents().plus(a).any { e ->
        e.tagName() in setOf("s", "del", "strike") || e.attr("style").contains("line-through", true) || e.className().contains("line-through", true)
    }

    /**
     * Blok unduhan Samehadaku: setiap `div.download-eps` berjudul `<p><b>MP4|MKV|x265 …</b></p>`; `ul > li` = `strong` (resolusi) +
     * `.download-eps-links a`. Semua blok dibaca (MP4, MKV, x265). Tautan berlabel "(RAR)/(ZIP)/(7Z)" dilewati tanpa permintaan jaringan.
     * Bila halaman tidak berstruktur begitu (mis. movie), tautan `a[href*=mediafire.com]` lain di halaman dipakai sebagai cadangan.
     * Urutan hasil: MP4/H.264 dulu, lalu MKV, lalu x265; di dalamnya resolusi tertinggi dulu.
     */
    fun parseLinks(doc: Document): List<Link> {
        val out = ArrayList<Link>()
        val seen = HashSet<String>()
        fun add(a: Element, res: String, heading: String) {
            if (struck(a)) return
            val href = a.absUrl("href").ifEmpty { a.attr("href") }
            // Ekstensi pada slug URL adalah bukti paling jujur: .rar/.zip/.7z = arsip (lewati); .mp4/.mkv = video walau situs melabelinya "(RAR)"
            // (Samehadaku menempelkan label "Mediafire (RAR)" pada SEMUA tautan, termasuk yang berkas MKV). Label hanya dipakai bila slug tanpa ekstensi.
            when (slugExt(href)) {
                in ARCHIVE_EXT -> return
                in ACCEPT_EXT -> {}
                else -> if (ARCHIVE_HINT_RE.containsMatchIn(a.text()) || ARCHIVE_HINT_RE.containsMatchIn(a.attr("title"))) return
            }
            val (url, direct) = classify(href) ?: return
            if (!seen.add(url)) return
            val h = heading.uppercase(Locale.ROOT)
            out += Link(url, direct, res, mkv = h.contains("MKV"), hevc = HEVC_RE.containsMatchIn(heading))
        }
        for (block in doc.select("div.download-eps")) {
            val heading = block.selectFirst("p b")?.text().orEmpty().ifEmpty { block.selectFirst("p")?.text().orEmpty() }
            for (li in block.select("ul > li")) {
                val res = resolutionOf(li.selectFirst("strong")?.text().orEmpty())
                val anchors = li.select(".download-eps-links a[href]").ifEmpty { li.select("a[href]") }
                for (a in anchors) add(a, res, heading)
            }
        }
        if (out.isEmpty()) {
            for (a in doc.select("a[href*=mediafire.com]")) {
                val li = a.closest("li")
                val res = resolutionOf(li?.selectFirst("strong")?.text().orEmpty()).ifEmpty { RES_RE.find(a.text())?.value?.lowercase(Locale.ROOT).orEmpty() }
                add(a, res, li?.closest("div")?.selectFirst("p b")?.text().orEmpty())
            }
        }
        return out.sortedWith(compareBy({ if (it.hevc) 1 else 0 }, { if (it.mkv) 1 else 0 }, { -(it.res.dropLast(1).toIntOrNull() ?: 0) }))
    }

    /**
     * Pilih tautan yang benar-benar diambil: [plain] pertama untuk H.264 (MP4/MKV biasa) DAN [hevc] pertama untuk x265, terpisah.
     * Dulu daftar dipotong `take(6)` sesudah diurutkan MP4 → MKV → x265, jadi pada halaman yang punya 7 tautan MP4+MKV (seperti Tenki no Ko:
     * 4 MP4 + 3 MKV) semua tautan x265 terbuang tanpa pernah dicoba.
     */
    fun pick(links: List<Link>, plain: Int = 4, hevc: Int = 3): List<Link> =
        links.filter { !it.hevc }.take(plain) + links.filter { it.hevc }.take(hevc)

    private fun decodeBase64(s: String): String? {
        val t = s.trim()
        if (t.isEmpty()) return null
        val bytes = runCatching { java.util.Base64.getDecoder().decode(t) }.getOrNull()
            ?: runCatching { java.util.Base64.getUrlDecoder().decode(t) }.getOrNull()
            ?: runCatching { java.util.Base64.getMimeDecoder().decode(t) }.getOrNull()
            ?: return null
        return String(bytes, Charsets.UTF_8).trim()
    }

    /**
     * Alamat file langsung dari HTML halaman MediaFire: `a#downloadButton`; bila memakai `data-scrambled-url` (Base64) tombol itu
     * didekode dulu, bila tidak `href`-nya dipakai. null = tombol tidak ada / bukan `download*.mediafire.com` (file dihapus,
     * diblokir, atau halaman verifikasi).
     */
    fun directFromHtml(html: String): String? {
        val doc = Jsoup.parse(html)
        fun clean(u: String) = u.trim().replace("&amp;", "&").replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
        // 1) tombol resmi: a#downloadButton / a[data-scrambled-url] (Base64) / href langsung
        val btn = doc.selectFirst("a#downloadButton") ?: doc.selectFirst("[data-scrambled-url]")
        if (btn != null) {
            val scrambled = decodeBase64(btn.attr("data-scrambled-url"))
            val cand = scrambled?.takeIf { DIRECT_RE.matches(it) } ?: btn.attr("href").trim()
            if (DIRECT_RE.matches(cand)) return clean(cand)
        }
        // 2) markup berubah (id lain / tombol di tag lain): tautan unduh pertama ke download*.mediafire.com di atribut mana pun
        doc.select("a[href]").map { it.attr("href").trim() }.firstOrNull { DIRECT_RE.matches(it) }?.let { return clean(it) }
        doc.select("[data-scrambled-url]").mapNotNull { decodeBase64(it.attr("data-scrambled-url")) }.firstOrNull { DIRECT_RE.matches(it) }?.let { return clean(it) }
        // 3) terakhir: cari mentah di seluruh HTML (skrip / JSON tertanam)
        return RAW_DIRECT_RE.find(html)?.value?.let { clean(it) }?.takeIf { DIRECT_RE.matches(it) }
    }

    /** Nama file dari alamat langsung (segmen path terakhir, di-decode); cadangan: nama di halaman MediaFire. */
    fun fileName(directUrl: String, html: String? = null): String {
        // tanpa java.net.URI: nama file bertanda kurung siku ([BD]…[x265]) yang belum di-encode membuat URI melempar galat
        val seg = directUrl.substringBefore('#').substringBefore('?').trimEnd('/').substringAfterLast('/')
        val dec = runCatching { URLDecoder.decode(seg, "UTF-8") }.getOrDefault(seg)
        if (dec.contains('.')) return dec
        val doc = html?.let { Jsoup.parse(it) }
        return doc?.selectFirst("div.dl-btn-label")?.attr("title")?.takeIf { it.isNotBlank() }
            ?: doc?.selectFirst("div.filename")?.text()?.takeIf { it.isNotBlank() }
            ?: dec
    }

    /** Hanya .mp4 dan .mkv (x265/HEVC tetap diterima); .zip/.rar/.7z dan lainnya ditolak. */
    fun accepts(name: String): Boolean = name.substringAfterLast('.', "").lowercase(Locale.ROOT) in ACCEPT_EXT

    /** Label resolusi: resolusi + (MKV) + (x265), mis. "720p", "720p x265", "1080p MKV x265". Tanpa keterangan = "Direct". */
    fun quality(link: Link, name: String): String {
        val res = link.res.ifEmpty { RES_RE.find(name)?.value?.lowercase(Locale.ROOT).orEmpty() }
        val mkv = name.substringAfterLast('.', "").equals("mkv", true)
        val hevc = link.hevc || HEVC_RE.containsMatchIn(name)
        return listOf(res, if (mkv) "MKV" else "", if (hevc) "x265" else "").filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { "Direct" }
    }

    /** Rangkum satu hasil bila [html] (halaman MediaFire) valid; null bila file mati / bukan MP4-MKV. */
    fun resolve(link: Link, html: String?): Resolved? {
        val direct = if (link.direct) link.url else html?.let { directFromHtml(it) } ?: return null
        val name = fileName(direct, html)
        if (!accepts(name)) return null
        return Resolved(direct, name, quality(link, name))
    }
}
