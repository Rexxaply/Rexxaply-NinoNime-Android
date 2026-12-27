package com.ninonime.app.data.komik

import com.ninonime.app.data.ApiError
import com.ninonime.app.data.source.SourceHttp
import java.net.URLEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject

/** Kiryuu lewat jaringan HP: cadangan saat situsnya menolak server `ninokuu-api` (lihat [KomikApi]). Parameter katalognya sama dengan server. */
object KiryuuDirect {
    private val site get() = KomikSourceConfig.site("kiryuu", KiryuuParser.SITE)
    private val TYPE = mapOf("manga" to "Manga", "manhwa" to "Manhwa", "manhua" to "Manhua")
    private val STATUS = mapOf("ongoing" to "ongoing", "completed" to "tamat", "hiatus" to "hiatus")
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private suspend fun props(url: String): JsonObject = try {
        KiryuuParser.props(SourceHttp.get(url, mapOf(
            "Accept" to "text/html,application/xhtml+xml,*/*;q=0.8", "Accept-Language" to "id-ID,id;q=0.9,en;q=0.7", "Referer" to "$site/",
        )))
    } catch (e: CancellationException) { throw e } catch (e: KomikError) { throw e } catch (e: Exception) {
        if ((e as? ApiError)?.status == 404) throw KomikError("Komik ini tidak ada lagi di Kiryuu.")
        KomikSourceConfig.onDirectFail()
        throw KomikError("Kiryuu tidak bisa dijangkau dari HP: ${e.message ?: "jaringan bermasalah"}", blocked = true)
    }

    suspend fun browse(q: String, type: String, status: String, sort: String, page: Int, genres: List<String>): KomikPageList {
        val p = StringBuilder("$site/manga?sort=").append(if (sort == "popular") "popular" else "latest_update").append("&page=").append(page.coerceAtLeast(1))
        if (q.isNotBlank()) p.append("&search=").append(enc(q.trim()))
        TYPE[type]?.let { p.append("&type%5B%5D=").append(it) }
        STATUS[status]?.let { p.append("&status%5B%5D=").append(it) }
        genres.firstOrNull()?.let { p.append("&genre%5B%5D=").append(enc(it)) }
        return KiryuuParser.list(props(p.toString()))
    }

    suspend fun detail(id: String): KomikDetail = KiryuuParser.detail(props("$site/manga/${KiryuuParser.slug(id)}"), site)

    suspend fun pages(chapterId: String): KomikPageSet {
        val url = KiryuuParser.chapterUrl(chapterId, site)
        return KomikPageSet(url, KiryuuParser.pages(props(url), site))
    }
}
