package com.ninonime.app.data.komik

import com.ninonime.app.data.source.SourceHttp
import java.net.URI
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Komiku lewat jaringan HP (sama dengan KOMI di native.js Ninokuu). Dipakai saat server ditolak Cloudflare:
 * [KomikApi] menandai Komiku "lewat HP" selama 30 menit lalu memanggil objek ini.
 */
object KomikuDirect {
    // domain bisa diganti lewat Panel developer → Domain Ninokuu (KomikSourceConfig)
    private val SITE get() = KomikSourceConfig.site("komiku", "https://komiku.org")
    private val API get() = KomikSourceConfig.api("komiku", "https://api.komiku.org")
    private val H get() = mapOf(
        "Accept" to "text/html,application/xhtml+xml,*/*;q=0.8", "Accept-Language" to "id-ID,id;q=0.9,en;q=0.7",
        "Referer" to "$SITE/", "Sec-Fetch-Dest" to "document", "Sec-Fetch-Mode" to "navigate", "Sec-Fetch-Site" to "same-origin",
    )
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private suspend fun html(url: String): Document = try { SourceHttp.doc(url, H) }
        catch (e: Exception) { KomikSourceConfig.onDirectFail(); throw KomikError("Komiku tidak bisa dijangkau dari HP: ${e.message ?: "jaringan bermasalah"}", blocked = true) }

    private fun txt(e: Element?) = e?.text()?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
    private fun imgOf(im: Element?): String {
        if (im == null) return ""
        for (a in listOf("data-lazy-src", "data-src", "data-cfsrc", "data-original", "src")) {
            val v = im.absUrl(a).ifEmpty { im.attr(a) }
            if (v.isNotEmpty() && !v.startsWith("data:") && !Regex("\\.(svg|gif)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(v)) return v
        }
        return ""
    }
    private fun cover(c: String, w: Int): String = runCatching {
        val u = URI(c.substringBefore('?'))
        val m = Regex("^(thumbnail|img|cover)\\.komiku\\.([a-z]+)$", RegexOption.IGNORE_CASE).find(u.host ?: "") ?: return c.substringBefore('?')
        // sampul (thumbnail) kini di .to — thumbnail.komiku.org sudah tidak ada di DNS; img/cover tetap .org
        val kind = m.groupValues[1].lowercase()
        val host = if (kind == "thumbnail") KomikSourceConfig.coverHost("komiku").ifEmpty { "thumbnail.komiku.to" } else "$kind.komiku.org"
        val q = if (host.startsWith("thumbnail.")) "?w=$w" else ""
        "${u.scheme}://$host${u.rawPath}$q"
    }.getOrDefault(c)

    private fun chNum(name: String, url: String): String {
        val m = Regex("(?:chapter|chap|ch\\.?|bab|episode|ep\\.?)\\s*[-:#]?\\s*(\\d+(?:[.,]\\d+)?)", RegexOption.IGNORE_CASE).find(name)
            ?: Regex("(?:chapter|ch|bab|episode|ep)[-_]?(\\d+(?:[-.]\\d+)?)/?$", RegexOption.IGNORE_CASE).find(url)
            ?: Regex("(\\d+(?:\\.\\d+)?)").find(name) ?: return ""
        return m.groupValues[1].replaceFirst(Regex("[,-]"), ".").replaceFirst(Regex("^0+(?=\\d)"), "")
    }
    private fun chTitle(name: String) = Regex("^\\s*(?:chapter|chap|ch\\.?|bab|episode|ep\\.?)?\\s*[\\d.,]+\\s*[-–:]\\s*(.+)$", RegexOption.IGNORE_CASE).find(name)?.groupValues?.get(1)?.trim().orEmpty()

    private val MON = mapOf("jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "mei" to 5, "may" to 5, "jun" to 6, "jul" to 7, "agu" to 8, "agt" to 8, "aug" to 8, "sep" to 9, "okt" to 10, "oct" to 10, "nov" to 11, "des" to 12, "dec" to 12)
    private fun date(s: String): String = runCatching {
        val t = s.trim().lowercase()
        Regex("^(\\d{1,2})/(\\d{1,2})/(\\d{4})$").find(t)?.let { m ->
            return LocalDate.of(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt()).atStartOfDay().toInstant(ZoneOffset.UTC).toString()
        }
        Regex("(\\d+)\\s*(detik|menit|jam|hari|minggu|bulan|tahun)").find(t)?.let { m ->
            val unit = mapOf("detik" to 1L, "menit" to 60L, "jam" to 3600L, "hari" to 86400L, "minggu" to 604800L, "bulan" to 2592000L, "tahun" to 31536000L)[m.groupValues[2]] ?: 0L
            return Instant.now().minusSeconds(m.groupValues[1].toLong() * unit).toString()
        }
        Regex("(\\d{1,2})\\s+([a-z]{3})[a-z]*\\.?,?\\s+(\\d{4})").find(t)?.let { m ->
            val mo = MON[m.groupValues[2]] ?: return@let null
            return LocalDate.of(m.groupValues[3].toInt(), mo, m.groupValues[1].toInt()).atStartOfDay().toInstant(ZoneOffset.UTC).toString()
        }
        ""
    }.getOrDefault("")

    private fun status(s: String): String {
        val t = s.lowercase()
        return when { "tamat" in t || "end" in t || "complet" in t || "selesai" in t -> "completed"; "hiatus" in t -> "hiatus"; t.isNotBlank() -> "ongoing"; else -> "" }
    }

    /** Satu halaman situs (±10 komik). */
    private suspend fun srcPage(sp: Int, q: String, type: String, status: String, sort: String, genres: List<String>): Pair<List<KomikItem>, Boolean> {
        val p = StringBuilder("$API/manga/").append(if (sp > 1) "page/$sp/" else "").append("?")
        if (q.isNotBlank()) p.append("s=").append(enc(q)).append('&')
        p.append("orderby=").append(if (sort == "popular") "meta_value_num" else "modified")
        if (type.isNotEmpty()) p.append("&tipe=").append(enc(type))
        genres.getOrNull(0)?.let { p.append("&genre=").append(enc(it)) }
        genres.getOrNull(1)?.let { p.append("&genre2=").append(enc(it)) }
        if (status == "ongoing" || status == "completed") p.append("&statusmanga=").append(if (status == "ongoing") "ongoing" else "end")
        val d = html(p.toString())
        val items = d.select(".bge").mapNotNull { el ->
            val h3 = el.selectFirst("h3") ?: return@mapNotNull null
            val title = txt(h3).ifEmpty { return@mapNotNull null }
            val a = el.select("a[href]").firstOrNull { it.selectFirst("h3") != null } ?: return@mapNotNull null
            val href = a.absUrl("href").ifEmpty { SITE + a.attr("href") }
            val tp = Regex("\\b(manga|manhwa|manhua)\\b", RegexOption.IGNORE_CASE).find(txt(el.selectFirst(".tpe1_inf")))?.groupValues?.get(1)?.lowercase() ?: type
            KomikItem("komiku", href, title, cover(imgOf(el.selectFirst("img")), 300), tp, "", "")
        }
        return items to (items.size >= 10)
    }

    suspend fun browse(q: String, type: String, status: String, sort: String, page: Int, limit: Int, genres: List<String>): KomikPageList {
        // halaman aplikasi (limit) disusun dari halaman situs (±10 komik per halaman), seperti Ninokuu
        val pg = page.coerceAtLeast(1); val lim = limit.coerceIn(1, 30); val per = 10
        val start = (pg - 1) * lim; val end = start + lim
        val out = ArrayList<KomikItem>(); var hasNext = false
        var sp = start / per + 1
        while (sp <= (end - 1) / per + 1) {
            val (items, next) = srcPage(sp, q, type, status, sort, genres)
            val base = (sp - 1) * per
            items.forEachIndexed { i, it -> if (base + i in start until end) out += it }
            hasNext = next
            if (!next || items.isEmpty()) break
            sp++
        }
        return KomikPageList(out, hasNext)
    }

    /** Halaman chapter langsung dari HP (id chapter = alamat halamannya). */
    suspend fun pages(chapterId: String): KomikPageSet {
        val host = runCatching { URI(chapterId).host.orEmpty() }.getOrDefault("")
        if (!Regex("(^|\\.)komiku\\.(org|to|id)$").containsMatchIn(host)) throw KomikError("Link bukan dari Komiku")
        val d = html(chapterId)
        val imgs = d.select("#Baca_Komik img").map { imgOf(it) }.filter { it.isNotEmpty() && !Regex("komiku-promosi|promo|banner|iklan|ganti-?server|server-?gambar", RegexOption.IGNORE_CASE).containsMatchIn(it) }
        if (imgs.isEmpty()) throw KomikError("Chapter ini tidak berisi gambar.")
        return KomikPageSet(chapterId, imgs)
    }

    suspend fun detail(id: String): KomikDetail {
        val host = runCatching { URI(id).host.orEmpty() }.getOrDefault("")
        if (!Regex("(^|\\.)komiku\\.(org|to|id)$").containsMatchIn(host)) throw KomikError("Link bukan dari Komiku")
        val d = html(id)
        fun row(re: Regex): String {
            for (td in d.select("td")) if (re.containsMatchIn(txt(td))) { val n = td.nextElementSibling(); if (n?.tagName() == "td") return txt(n) }
            return ""
        }
        val title = txt(d.selectFirst("h1")).replaceFirst(Regex("^komik\\s+", RegexOption.IGNORE_CASE), "").ifEmpty { d.selectFirst("meta[property=og:title]")?.attr("content").orEmpty() }
        val cv = imgOf(d.selectFirst(".ims img") ?: d.selectFirst("img[itemprop=image]"))
        val desc = txt(d.selectFirst("#Sinopsis p") ?: d.selectFirst("p.desc"))
        val tags = d.select("ul.genre li.genre").map { txt(it) }.filter { it.isNotEmpty() }.take(8)
        val chs = d.selectFirst("#Daftar_Chapter")?.select("tr")?.mapNotNull { tr ->
            val td = tr.selectFirst(".judulseries") ?: return@mapNotNull null
            val a = td.selectFirst("a[href]") ?: return@mapNotNull null
            val url = a.absUrl("href").ifEmpty { a.attr("href") }
            val name = txt(a)
            KomikChapter(url, chNum(name, url), chTitle(name), date(txt(tr.selectFirst(".tanggalseries"))), url)
        }.orEmpty().distinctBy { it.id }
        val tp = Regex("\\b(manga|manhwa|manhua)\\b", RegexOption.IGNORE_CASE).find(row(Regex("^(jenis|tipe|type)", RegexOption.IGNORE_CASE)))?.groupValues?.get(1)?.lowercase().orEmpty()
        return KomikDetail(
            "komiku", id, title, cover(cv, 500), desc, status(row(Regex("^status", RegexOption.IGNORE_CASE))), tags,
            row(Regex("^(pengarang|komikus|author)", RegexOption.IGNORE_CASE)), "",
            row(Regex("^(pembaca|dibaca|dilihat|views?)", RegexOption.IGNORE_CASE)).filter { it.isDigit() }, id, chs, null,
            type = tp, publisher = row(Regex("^(penerbit|publisher|serialisasi|serialization)", RegexOption.IGNORE_CASE)).take(120),
        )
    }
}
