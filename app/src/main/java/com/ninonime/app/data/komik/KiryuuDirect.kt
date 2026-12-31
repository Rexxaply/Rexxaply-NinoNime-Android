package com.ninonime.app.data.komik

import com.ninonime.app.data.ApiError
import com.ninonime.app.data.source.SourceHttp
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** Kiryuu lewat jaringan HP: jalur utamanya di [KomikApi], server `ninokuu-api` cadangannya. Bentuk balasan situsnya di [KiryuuParser]. */
object KiryuuDirect {
    // domain bisa diganti lewat Panel developer → Domain Ninokuu (KomikSourceConfig)
    val site get() = KiryuuParser.site(KomikSourceConfig.site("kiryuu", KiryuuParser.SITE))
    private const val AJAX = "/wp-admin/admin-ajax.php"
    private const val REST = "/wp-json/wp/v2"
    private val SORT = mapOf("popular" to "popular", "rating" to "rating", "az" to "title")
    private val STATUS = mapOf("ongoing" to "ongoing", "completed" to "completed", "hiatus" to "on-hiatus")
    /** slug → (id chapter → jalur halaman bacanya), dari daftar chapter terakhir yang dimuat. */
    private val paths = ConcurrentHashMap<String, Map<String, String>>()
    /** Kode formulir katalog: berlaku berjam-jam untuk semua pengunjung satu domain. */
    private class Nonce(val site: String, val at: Long, val v: String)
    @Volatile private var nonce: Nonce? = null

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun list(l: List<String>) = l.joinToString(",", "[", "]") { "\"$it\"" }

    private fun headers(page: Boolean = false) = mapOf("Accept-Language" to "id-ID,id;q=0.9,en;q=0.7", "Referer" to "$site/") + if (page) mapOf(
        "Accept" to "text/html,application/xhtml+xml,*/*;q=0.8",
    ) else mapOf("Accept" to "*/*", "Sec-Fetch-Dest" to "empty", "Sec-Fetch-Mode" to "cors", "Sec-Fetch-Site" to "same-origin")

    /** Galat jaringan dan HTTP → [KomikError.blocked], supaya [KomikApi] mencoba server. */
    private suspend fun <T> net(work: suspend () -> T): T = try { work() } catch (e: CancellationException) { throw e } catch (e: KomikError) { throw e } catch (e: Exception) {
        throw KomikError("Kiryuu tidak bisa dijangkau dari HP: ${e.message ?: "jaringan bermasalah"}", blocked = true)
    }
    private suspend fun rest(q: String): JsonArray = net { KiryuuParser.array(SourceHttp.get("$site$REST/$q", headers())) }

    private suspend fun nonce(fresh: Boolean): String {
        val now = System.currentTimeMillis(); val s = site
        nonce?.takeIf { !fresh && it.site == s && now - it.at < 3 * 3600_000L }?.let { return it.v }
        return KiryuuParser.nonce(SourceHttp.get("$s$AJAX?type=search_form&action=get_nonce", headers())).also { nonce = Nonce(s, now, it) }
    }

    /** Kode formulir yang kedaluwarsa dijawab 403 atau hanya "-1" / "0": diambil ulang sekali. */
    private suspend fun search(form: Map<String, String>): String {
        suspend fun ask(fresh: Boolean) = SourceHttp.postForm("$site$AJAX?action=advanced_search", form + ("nonce" to nonce(fresh)), headers() + ("Origin" to site))
        val r = try { ask(false) } catch (e: ApiError) { if (e.status != 403 && e.status != 400) throw e; "" }
        return if (r.trim().length > 2) r else ask(true)
    }

    private const val CARD = "_embed=wp:featuredmedia&_fields=id,slug,title,metadata,_links.wp:featuredmedia,_embedded"

    suspend fun browse(q: String, type: String, status: String, sort: String, page: Int, genres: List<String>): KomikPageList {
        val html = net {
            search(mapOf(
                "inclusion" to "AND", "exclusion" to "OR", "page" to page.coerceAtLeast(1).toString(), "genre" to list(genres), "genre_exclude" to "[]",
                "author" to "[]", "artist" to "[]", "project" to "0", "type" to list(listOfNotNull(type.takeIf { it in KomikFilters.TYPES })),
                "status" to list(listOfNotNull(STATUS[status])), "order" to if (sort == "az") "asc" else "desc", "orderby" to (SORT[sort] ?: "updated"), "query" to q.trim(),
            ))
        }
        val (slugs, next) = KiryuuParser.cards(html)
        if (slugs.isEmpty()) {
            // katalog tanpa saringan tidak mungkin kosong: tampilan situsnya yang berubah
            if (q.isBlank() && genres.isEmpty() && type.isEmpty() && status.isEmpty() && page <= 1) throw KomikError("Katalog Kiryuu tidak terbaca. Mungkin situsnya berubah.", blocked = true)
            return KomikPageList(emptyList(), false)
        }
        return KiryuuParser.list(rest("manga?per_page=${slugs.size}&slug=${enc(slugs.joinToString(","))}&$CARD"), slugs, next, KiryuuParser.latest(html))
    }

    /** Bagian atas daftar chapter yang dibaca: cukup untuk ±450 chapter terbaru beserta tanggalnya. */
    private const val LIST_BYTES = 2L * 1024 * 1024
    private const val INFO = "_embed=wp:featuredmedia&_fields=id,slug,title,content,metadata,_links.wp:featuredmedia,_embedded"

    private suspend fun info(id: String): JsonObject {
        val s = KiryuuParser.slug(id)
        val by = if (s.all(Char::isDigit)) "include=$s" else "slug=${enc(s)}"
        rest("manga?$by&$INFO").firstOrNull().obj()?.let { return it }
        // slug-nya berganti: cari lewat beberapa kata pertamanya
        if (!s.all(Char::isDigit)) KiryuuParser.match(s, rest("manga?per_page=10&search=${enc(s.removePrefix("the-").split('-').take(5).joinToString(" "))}&$INFO"))?.let { return it }
        throw KomikError("Komik ini tidak ada lagi di Kiryuu. Coba cari judulnya di sumber lain.")
    }

    private suspend fun chapters(o: JsonObject): List<KomikChapter> {
        val slug = o["slug"].str(); val id = o["id"].str()
        val (html, cut) = net { SourceHttp.getPart("$site$AJAX?manga_id=$id&page=1&action=chapter_list", headers(), LIST_BYTES) }
        var l = KiryuuParser.chapters(html, slug, site)
        if (cut) l.firstOrNull()?.let { c ->
            l = KiryuuParser.chapters(html, slug, site, net { SourceHttp.get("$site$AJAX?manga_id=$id&chapter_id=${KiryuuParser.post(c.url)}&type=manga&action=chapter_selects", headers()) })
        }
        if (paths.size > 30) paths.clear()
        paths[slug] = l.associate { it.id to it.url.removePrefix(site) }
        return l
    }

    suspend fun detail(id: String): KomikDetail { val o = info(id); return KiryuuParser.detail(id, o, chapters(o), site) }

    suspend fun pages(chapterId: String): KomikPageSet {
        val id = KiryuuParser.canon(chapterId); val slug = KiryuuParser.chapterSlug(id)
        val path = KiryuuParser.chapterPath(chapterId) ?: paths[slug]?.get(id) ?: run {
            // dibuka tanpa halaman info (lanjut baca, unduhan): daftar chapternya belum ada
            val l = chapters(info(slug)); val n = id.substringAfterLast('/')
            (l.firstOrNull { it.id == id } ?: l.firstOrNull { it.ch == n })?.url?.removePrefix(site)
        } ?: throw KomikError("Chapter ini tidak ada lagi di Kiryuu.")
        return KomikPageSet(site + path, KiryuuParser.pages(net { SourceHttp.get(site + path, headers(page = true)) }))
    }

    suspend fun filters(): KomikFilterData = KiryuuParser.filters(rest("genre?per_page=100&orderby=count&order=desc&_fields=name,slug,count"))
}
