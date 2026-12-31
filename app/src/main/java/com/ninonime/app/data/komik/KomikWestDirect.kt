package com.ninonime.app.data.komik

import com.ninonime.app.data.ApiError
import com.ninonime.app.data.source.SourceHttp
import java.net.URLEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.jsoup.Jsoup
import java.time.Instant

/**
 * WestManga langsung dari jaringan HP (sama dengan WEST di native.js Ninokuu). API JSON `/api/...` butuh token kunjungan
 * (header `X-WM-Visit`) dari `/api/visit-token`; token kedaluwarsa (403/404) diambil ulang sekali, lalu domain cermin dicoba.
 * Domain bisa diganti di Panel developer → Ninokuu ([KomikSourceConfig]); kosong = bawaan di bawah.
 */
object KomikWestDirect {
    private val DEFAULT_SITES = listOf("https://v1.westmanga.my", "https://v1.westmanga.top")
    private val parser = Json { ignoreUnknownKeys = true; isLenient = true }
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun sites(): List<String> {
        val l = KomikSourceConfig.entry("westmanga").site.split(',').map { KomikSourceConfig.origin(it) }.filter { it.isNotEmpty() }
        return l.ifEmpty { DEFAULT_SITES }
    }

    @Volatile private var base = DEFAULT_SITES[0]
    @Volatile private var tok: String? = null
    @Volatile private var tokExp = 0L

    /** Referer untuk gambar sampul/halaman WestManga. */
    val referer: String get() = "$base/"

    private fun abs(u: String): String = when {
        u.isEmpty() -> ""
        u.startsWith("http", ignoreCase = true) -> u
        else -> base + (if (u.startsWith("/")) "" else "/") + u
    }

    private const val UA = "Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    /**
     * GET lewat OkHttp (DoH); bila Cloudflare membalas 403 coba sekali lagi lewat HttpURLConnection bawaan Android: Ninokuu (Capacitor) memakai
     * jalur itu dan lolos, sedangkan sidik TLS OkHttp kadang ditolak Cloudflare.
     */
    private suspend fun fetch(url: String, extra: Map<String, String>): String {
        // tiru permintaan Chrome biasa persis seperti Ninokuu (native.js): Referer situs asal + header Accept/Sec-Fetch; tanpa ini Cloudflare membalas 403
        val u = java.net.URL(url)
        val headers = mapOf(
            "Accept" to "application/json, text/plain, */*", "Accept-Language" to "id-ID,id;q=0.9,en;q=0.7", "Referer" to "${u.protocol}://${u.host}/",
            "Sec-Fetch-Dest" to "empty", "Sec-Fetch-Mode" to "cors", "Sec-Fetch-Site" to "same-origin",
        ) + extra
        return fetchRaw(url, headers)
    }

    private suspend fun fetchRaw(url: String, headers: Map<String, String>): String =
        try { SourceHttp.get(url, headers) }
        catch (e: CancellationException) { throw e }
        catch (e: ApiError) {
            if (e.status != 403) throw e
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                try {
                    c.connectTimeout = 15_000; c.readTimeout = 20_000
                    c.setRequestProperty("User-Agent", UA); c.setRequestProperty("Accept", "application/json, text/plain, */*")
                    headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
                    val code = c.responseCode
                    if (code !in 200..299) throw ApiError("Sumber membalas HTTP $code", code)
                    c.inputStream.bufferedReader().use { it.readText() }
                } finally { c.disconnect() }
            }
        }

    private suspend fun token(b: String, force: Boolean): String {
        if (!force && tok != null && System.currentTimeMillis() < tokExp - 5 * 60_000L) return tok.orEmpty()
        try {
            val j = parser.parseToJsonElement(fetch("$b/api/visit-token", emptyMap())).jsonObject
            if (j["status"].str().let { it == "true" } && j["token"].str().isNotEmpty()) {
                tok = j["token"].str()
                tokExp = j["expires_at"].str().toLongOrNull()?.times(1000) ?: (System.currentTimeMillis() + 3600_000L)
            }
        } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        return tok.orEmpty()
    }

    private suspend fun get(path: String): JsonObject {
        val list = sites()
        if (base !in list) { base = list[0]; tok = null }          // domain diganti lewat config
        var last: Exception? = null
        for (b in listOf(base) + list.filter { it != base }) {
            if (b != base) tok = null                              // token terikat ke domainnya
            base = b
            for (force in listOf(false, true)) {
                try {
                    val t = token(b, force)
                    val text = fetch(b + path, if (t.isNotEmpty()) mapOf("X-WM-Visit" to t, "Referer" to "$b/") else mapOf("Referer" to "$b/"))
                    return parser.parseToJsonElement(text).jsonObject
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { last = e; if (!(e is ApiError && (e.status == 403 || e.status == 404))) break }
            }
        }
        throw KomikError("WestManga dari HP: ${last?.message ?: "jaringan bermasalah"}", blocked = true).also { KomikSourceConfig.onDirectFail() }
    }

    /** Halaman chapter langsung dari HP (token kunjungan). */
    suspend fun pages(chapterId: String): KomikPageSet {
        val d = get("/api/v/${enc(chapterId)}")["data"].obj()
        val imgs = d?.get("images").arr().map { abs(it.str()) }.filter { it.isNotEmpty() }
        if (imgs.isEmpty()) throw KomikError("Chapter ini tidak berisi gambar.")
        return KomikPageSet("$base/", imgs)
    }

    private val TYPE = mapOf("JP" to "manga", "KR" to "manhwa", "CN" to "manhua")
    private val COUNTRY = mapOf("manga" to "JP", "manhwa" to "KR", "manhua" to "CN")
    private val SCORE_KEYS = listOf("user_rate", "rating", "score", "rate", "rating_avg", "avg_rating", "average_rating", "rating_value", "star", "stars")

    private fun score(vararg o: JsonObject?): String {
        for (x in o) for (k in SCORE_KEYS) { val v = x?.get(k).str(); if (v.isNotEmpty() && v != "0" && v != "0.0") return v }
        return ""
    }

    private fun status(s: String): String {
        val t = s.lowercase()
        return when { "tamat" in t || "end" in t || "complet" in t || "selesai" in t -> "completed"; "hiatus" in t -> "hiatus"; t.isNotBlank() -> "ongoing"; else -> "" }
    }

    private fun chapter(c: JsonObject): KomikChapter? {
        val slug = c["slug"].str(); if (slug.isEmpty()) return null
        val num = c["number"].str().trim()
        val n = num.replace(',', '.').toDoubleOrNull()
        val ch = if (num.isEmpty()) "" else if (n != null) (if (n == Math.floor(n) && n < 1e9) n.toLong().toString() else n.toString()) else num
        val at = c["updated_at"].obj()?.get("time").str().toLongOrNull()?.let { Instant.ofEpochSecond(it).toString() }.orEmpty()
        return KomikChapter(slug, ch, "", at, "$base/view/$slug")
    }

    suspend fun browse(q: String, type: String, status: String, sort: String, page: Int, limit: Int, genres: List<String> = emptyList()): KomikPageList {
        val pg = page.coerceAtLeast(1); val lim = limit.coerceIn(1, 30)
        val p = StringBuilder("page=$pg&per_page=$lim&type=Comic&orderBy=").append(when (sort) { "popular" -> "Popular"; "az" -> "Az"; "za" -> "Za"; else -> "Update" })
        if (q.isNotBlank()) p.append("&q=").append(enc(q))
        COUNTRY[type]?.let { p.append("&country=").append(it) }
        if (status.isNotEmpty()) p.append("&status=").append(enc(status.replaceFirstChar { it.uppercase() }))
        genres.forEach { p.append("&genre%5B%5D=").append(enc(it)) }
        val j = get("/api/contents?$p")
        val items = j["data"].arr().mapNotNull {
            val m = it as? JsonObject ?: return@mapNotNull null
            val slug = m["slug"].str(); if (slug.isEmpty()) null
            else KomikItem("westmanga", slug, m["title"].str().ifEmpty { slug }, abs(m["cover"].str()), TYPE[m["country_id"].str()] ?: type, score(m, m["stats"].obj()), "", genres = m["genres"].names())
        }
        val last = j["paginator"].obj()?.get("last_page").str().toIntOrNull()
        return KomikPageList(items, if (last != null) pg < last else items.size >= lim)
    }

    suspend fun detail(id: String): KomikDetail {
        val d = get("/api/comic/${enc(id)}")["data"].obj()?.takeIf { it["slug"].str().isNotEmpty() } ?: throw KomikError("Seri WestManga tidak ditemukan")
        val type = TYPE[d["country_id"].str()].orEmpty()
        val desc = Jsoup.parse(d["sinopsis"].str().replace(Regex("</p>\\s*<p[^>]*>", RegexOption.IGNORE_CASE), "\n\n").replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")).text().trim()
        val tags = (listOfNotNull(type.takeIf { it.isNotEmpty() }?.replaceFirstChar { it.uppercase() }) + d["genres"].arr().mapNotNull { (it as? JsonObject)?.get("name").str().ifEmpty { null } }).take(8)
        val views = d["views"].str().ifEmpty { d["view_count"].str() }.ifEmpty { d["stats"].obj()?.get("views").str().orEmpty() }
        return KomikDetail(
            "westmanga", id, d["title"].str().ifEmpty { id }, abs(d["cover"].str()), desc, status(d["status"].str()), tags,
            d["author"].str(), score(d, d["stats"].obj()), views, "$base/comic/${d["slug"].str()}",
            d["chapters"].arr().mapNotNull { (it as? JsonObject)?.let(::chapter) }.distinctBy { it.id }, null, type = type, publisher = d["publisher"].str(),
        )
    }

    suspend fun filters(): KomikFilterData {
        val g = get("/api/contents/genres")["data"].arr().mapNotNull {
            val x = it as? JsonObject ?: return@mapNotNull null
            val id = x["id"].str(); if (id.isEmpty()) null else KomikGenre(id, x["name"].str().ifEmpty { x["slug"].str() }.ifEmpty { id })
        }.sortedBy { it.name.lowercase() }
        return KomikFilterData(g, listOf("ongoing", "completed", "hiatus"), 10)
    }
}
