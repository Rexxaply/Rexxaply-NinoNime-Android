package com.ninonime.app.data.komik

import com.ninonime.app.data.source.SourceHttp
import java.net.URLEncoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Shinigami langsung dari jaringan HP (server ditolak Cloudflare). Alamat bisa diganti lewat baris `sources` di app_config
 * (Panel developer → Domain Ninokuu, [KomikSourceConfig]); kosong = bawaan yang sama dengan Ninokuu.
 */
object KomikDirect {
    private val API get() = KomikSourceConfig.api("shinigami", "https://api.shinigami.io")
    private val SITE get() = KomikSourceConfig.site("shinigami", "https://s2.shinigami.mx")
    private val H get() = mapOf("Origin" to SITE, "Referer" to "$SITE/")
    private val parser = Json { ignoreUnknownKeys = true; isLenient = true }
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private suspend fun get(path: String): JsonObject {
        val text = try { SourceHttp.get(API + path, H) } catch (e: Exception) { KomikSourceConfig.onDirectFail(); throw KomikError("Shinigami tidak bisa dihubungi dari jaringanmu.", blocked = true) }
        return runCatching { parser.parseToJsonElement(text).jsonObject }.getOrNull() ?: throw KomikError("Respons Shinigami tidak terbaca.")
    }

    private fun cover(o: JsonObject) = o["cover_portrait_url"].str().ifEmpty { o["cover_image_url"].str() }
    private fun num(o: JsonObject?, vararg k: String): String = k.firstNotNullOfOrNull { o?.get(it).str().ifEmpty { null } }.orEmpty()
    private fun score(o: JsonObject): String = num(o, "rating", "score", "average_rating").ifEmpty { num(o["stats"].obj(), "rating", "score") }
    private val ZERO = Regex("\\.0+$")
    private val STATUS = mapOf("1" to "ongoing", "2" to "completed", "3" to "hiatus")

    suspend fun browse(q: String, type: String, status: String, sort: String, page: Int, limit: Int, genres: List<String> = emptyList()): KomikPageList {
        val lim = limit.coerceIn(1, 30)
        val p = StringBuilder("limit=$lim&offset=${(page.coerceAtLeast(1) - 1) * lim}&sort_order=desc")
        p.append("&sort=").append(when (sort) { "popular" -> "popularity"; "rating" -> "rating"; else -> "latest" })
        if (q.isNotBlank()) p.append("&q=").append(enc(q))
        if (type.isNotEmpty()) p.append("&format=").append(enc(type))
        if (status.isNotEmpty()) p.append("&status=").append(enc(status))
        if (genres.isNotEmpty()) p.append("&genre_include=").append(enc(genres.joinToString(","))).append("&genre_include_mode=and")
        val j = get("/v1/manga/list?$p")
        val items = j["data"].arr().mapNotNull {
            val m = it as? JsonObject ?: return@mapNotNull null
            val id = m["manga_id"].str(); if (id.isEmpty()) null else KomikItem("shinigami", id, m["title"].str(), cover(m), type, score(m), "",
                m["latest_chapter_number"].str().replace(ZERO, ""), m["taxonomy"].obj()?.get("Genre").names(), m["user_rate"].str())
        }
        val more = (j["meta"].obj()?.get("has_next").str())
        return KomikPageList(items, if (more.isNotEmpty()) more == "true" else items.size >= lim)
    }

    private suspend fun chapters(id: String): List<KomikChapter> {
        val all = ArrayList<KomikChapter>()
        var cur = ""
        for (i in 0 until 10) {
            val j = get("/v1/chapter/${enc(id)}/list?limit=2000" + if (cur.isNotEmpty()) "&cursor=${enc(cur)}" else "")
            for (e in j["data"].arr()) {
                val c = e as? JsonObject ?: continue
                val cid = c["chapter_id"].str(); if (cid.isEmpty()) continue
                all += KomikChapter(cid, c["chapter_number"].str().replace(ZERO, ""), c["chapter_title"].str().trim(), c["release_date"].str(), "$SITE/chapter/$cid")
            }
            val meta = j["meta"].obj()
            cur = if (meta?.get("has_next").str() == "true") meta?.get("next_cursor").str().orEmpty() else ""
            if (cur.isEmpty()) break
        }
        return all.distinctBy { it.id }
    }

    suspend fun detail(id: String): KomikDetail {
        val d = get("/v1/manga/detail/${enc(id)}")["data"].obj() ?: throw KomikError("Seri Shinigami tidak ditemukan")
        val chs = chapters(id)
        val tax = d["taxonomy"].obj()
        fun names(k: String) = tax?.get(k).arr().mapNotNull { (it as? JsonObject)?.get("name").str().ifEmpty { null } }
        val fmt = names("Format").firstOrNull { it.lowercase() in KomikFilters.TYPES }.orEmpty().lowercase()
        return KomikDetail(
            "shinigami", id, d["title"].str(), cover(d), d["description"].str().trim(),
            STATUS[d["status"].str()] ?: d["status_name"].str().lowercase(),
            (names("Genre") + names("Format")).take(8), names("Author").joinToString(", "), score(d),
            num(d, "view_count", "views").ifEmpty { num(d["stats"].obj(), "view_count", "views") }, "$SITE/series/$id", chs, null, type = fmt, publisher = names("Publisher").firstOrNull().orEmpty(),
        )
    }

    /** Referer yang dibutuhkan situs gambar Shinigami. */
    /** Halaman chapter langsung dari HP (server ditolak Cloudflare). */
    suspend fun pages(chapterId: String): KomikPageSet {
        val d = get("/v1/chapter/detail/${enc(chapterId)}")["data"].obj()
        val base = d?.get("base_url").str(); val ch = d?.get("chapter").obj()
        val path = ch?.get("path").str()
        val imgs = ch?.get("data").arr().map { it.str() }.filter { it.isNotEmpty() }.map { f -> if (f.startsWith("http", ignoreCase = true)) f else base + path + f }
        if (imgs.isEmpty()) throw KomikError("Chapter ini tidak berisi gambar.")
        return KomikPageSet(REFERER, imgs)
    }

    val REFERER get() = "$SITE/"
}
