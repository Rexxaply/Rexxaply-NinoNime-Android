package com.ninonime.app.data.komik

import com.ninonime.app.data.ApiError
import com.ninonime.app.data.source.SourceHttp
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Komiku lewat jaringan HP: API JSON situs barunya, `komiku.to/api` (bentuknya di [KomikuParser]). Jalur utama Komiku di [KomikApi]; server
 * `ninokuu-api` hanya cadangan karena masih membaca tampilan situs lama.
 */
object KomikuDirect {
    // domain bisa diganti lewat Panel developer → Domain Ninokuu (KomikSourceConfig)
    private val site get() = KomikuParser.site(KomikSourceConfig.site("komiku", KomikuParser.SITE))
    private val parser = Json { ignoreUnknownKeys = true; isLenient = true }
    /** Slug lama → slug di situs baru, untuk judul yang berganti alamat. */
    private val moved = ConcurrentHashMap<String, String>()
    /** Slug yang sudah dicari dan tidak ada: tidak dicari lagi 30 menit (pencarian situsnya dibatasi per menit). */
    private val gone = ConcurrentHashMap<String, Long>()

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** null = situs menjawab "tidak ada" (404). Galat lain → [KomikError.blocked], supaya [KomikApi] mencoba server. */
    private suspend fun json(path: String): JsonElement? = try {
        parser.parseToJsonElement(SourceHttp.get("$site/api$path", mapOf(
            "Accept" to "application/json", "Accept-Language" to "id-ID,id;q=0.9,en;q=0.7", "Referer" to "$site/",
            "Sec-Fetch-Dest" to "empty", "Sec-Fetch-Mode" to "cors", "Sec-Fetch-Site" to "same-origin",
        )))
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        if ((e as? ApiError)?.status == 404) null
        else { KomikSourceConfig.onDirectFail(); throw KomikError("Komiku tidak bisa dijangkau dari HP: ${e.message ?: "jaringan bermasalah"}", blocked = true) }
    }

    private suspend fun obj(path: String): JsonObject? = json(path)?.let { it as? JsonObject ?: JsonObject(emptyMap()) }

    /** Coba slug yang mungkin dipakai situs baru ([KomikuParser.guesses]); [search] = bila semuanya tidak ada, cari lewat judulnya. */
    private suspend fun <T : Any> find(slug: String, search: Boolean = true, ask: suspend (String) -> T?): T {
        suspend fun hit(s: String): T? = ask(s)?.also { if (s != slug) moved[slug] = s }
        val tried = (listOfNotNull(moved[slug]) + KomikuParser.guesses(slug)).distinct()
        for (s in tried) hit(s)?.let { return it }
        if (search && System.currentTimeMillis() - (gone[slug] ?: 0L) > 30 * 60_000L) {
            for (q in KomikuParser.words(slug)) {
                val s = obj("/search?q=${enc(q)}&page=1&per_page=30")?.let { KomikuParser.match(slug, it) }
                if (s != null && s !in tried) hit(s)?.let { return it }
            }
            gone[slug] = System.currentTimeMillis()
        }
        throw KomikError("Komik ini tidak ada lagi di Komiku. Coba cari judulnya di sumber lain.")
    }

    suspend fun browse(q: String, type: String, status: String, sort: String, page: Int, limit: Int, genres: List<String>): KomikPageList {
        val tail = "&page=${page.coerceAtLeast(1)}&per_page=${limit.coerceIn(1, 60)}"
        if (q.isNotBlank()) return KomikuParser.list(obj("/search?q=${enc(q.trim())}$tail") ?: JsonObject(emptyMap()), type, status)
        val p = StringBuilder("/comics?sort=").append(if (sort == "popular") "popular" else "latest").append(tail)
        if (type.isNotEmpty()) p.append("&tipe=").append(enc(type))
        if (status.isNotEmpty()) p.append("&status=").append(enc(status))
        genres.firstOrNull()?.let { p.append("&genre=").append(enc(it)) }
        return KomikuParser.list(obj(p.toString()) ?: JsonObject(emptyMap()))
    }

    private fun slugOf(id: String) = KomikuParser.slug(id) ?: throw KomikError("Link bukan dari Komiku")

    /** Info komik tanpa daftar chapter (satu permintaan saja, untuk sampul tegak). */
    suspend fun info(id: String): KomikDetail = find(slugOf(id), search = false) { s -> obj("/comics/${enc(s)}")?.let { KomikuParser.detail(id, it, null, site) } }

    suspend fun detail(id: String): KomikDetail = find(slugOf(id)) { s ->
        coroutineScope {
            val chapters = async { obj("/comics/${enc(s)}/chapters") }
            val c = obj("/comics/${enc(s)}")
            val l = chapters.await()
            if (c == null) null else KomikuParser.detail(id, c, l ?: JsonObject(emptyMap()), site)
        }
    }

    /** Halaman chapter (id chapter = alamat halamannya, bentuk lama maupun baru). */
    suspend fun pages(chapterId: String): KomikPageSet {
        val (slug, n) = KomikuParser.chapterRef(chapterId) ?: throw KomikError("Link bukan dari Komiku")
        suspend fun ask(s: String) = obj("/comics/${enc(s)}/chapters/$n/pages")?.let(KomikuParser::pages)
        val first = moved[slug] ?: KomikuParser.guesses(slug).firstOrNull() ?: throw KomikError("Link bukan dari Komiku")
        val images = ask(first) ?: run {
            // tidak ada: komiknya berganti slug, atau memang chapter ini yang hilang
            val s = find(slug) { s -> obj("/comics/${enc(s)}")?.let { s } }
            if (s == first) null else ask(s)
        } ?: throw KomikError("Chapter ini tidak ada lagi di Komiku.")
        return KomikPageSet("$site/", images)
    }

    suspend fun filters(): KomikFilterData = KomikuParser.filters(json("/taxonomies").arr())
}
