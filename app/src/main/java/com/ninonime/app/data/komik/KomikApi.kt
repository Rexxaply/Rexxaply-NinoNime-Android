package com.ninonime.app.data.komik

import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Supa
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Sumber komik yang tersedia di Mode Baca (Tahap 1). WestManga menyusul di Tahap 2. */
data class KomikSource(val id: String, val name: String, val viaPhone: Boolean = false)

val KOMIK_SOURCES = listOf(
    KomikSource("komiku", "Komiku"), KomikSource("kiryuu", "Kiryuu"),
    KomikSource("bacakomik", "BacaKomik"), KomikSource("shinigami", "Shinigami", viaPhone = true),
)

/**
 * Pintu data komik: Edge Function `ninokuu-api` (global, sama dengan web Ninokuu) untuk Komiku/Kiryuu/BacaKomik,
 * dan [KomikDirect] (jaringan HP) untuk Shinigami yang menolak server (Cloudflare).
 * Gambar tidak pernah lewat Supabase (lihat [KomikImg]).
 */
object KomikApi {
    private val JSON = "application/json".toMediaType()
    private val parser = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun call(body: JsonObject): JsonObject = withContext(Dispatchers.IO) {
        val token = Supa.accessToken()
        val req = Request.Builder().url(BuildConfig.SUPABASE_URL + "/functions/v1/ninokuu-api")
            .header("apikey", BuildConfig.SUPABASE_ANON_KEY)
            .header("Authorization", "Bearer " + (token ?: BuildConfig.SUPABASE_ANON_KEY))
            .post(body.toString().toRequestBody(JSON)).build()
        try {
            Supa.http.newCall(req).execute().use { r ->
                val text = r.body?.string().orEmpty()
                val o = runCatching { parser.parseToJsonElement(text).jsonObject }.getOrNull()
                if (!r.isSuccessful || o == null) {
                    val msg = o?.get("error")?.let { (it as? JsonPrimitive)?.content }
                    val blocked = (o?.get("blocked") as? JsonPrimitive)?.content == "true"
                    throw KomikError(msg ?: "Server komik tidak menjawab (${r.code})", blocked)
                }
                o
            }
        } catch (e: IOException) { throw KomikError("Jaringan bermasalah. Coba lagi.") }
    }

    private fun isDirect(src: String) = KOMIK_SOURCES.firstOrNull { it.id == src }?.viaPhone == true

    suspend fun browse(src: String, q: String = "", type: String = "", status: String = "", sort: String = "update", page: Int = 1, limit: Int = 24): KomikPageList {
        if (isDirect(src)) return KomikDirect.browse(q, type, status, sort, page, limit)
        val o = call(buildJsonObject {
            put("action", "browse"); put("source", src); put("q", q); put("type", type); put("status", status)
            put("genres", JsonArray(emptyList())); put("sort", sort); put("page", page); put("limit", limit)
        })
        return KomikModels.parseBrowse(src, o)
    }

    suspend fun detail(src: String, id: String): KomikDetail {
        if (isDirect(src)) return KomikDirect.detail(id)
        val o = call(buildJsonObject { put("action", "detail"); put("source", src); put("comic_id", id) })
        return KomikModels.parseDetail(src, id, o)
    }

    /** Sambungan daftar chapter untuk seri yang chapternya dipotong server (offset dari [KomikDetail.moreOffset]). */
    suspend fun moreChapters(src: String, id: String, offset: Int): Pair<List<KomikChapter>, Int?> {
        val o = call(buildJsonObject { put("action", "more_chapters"); put("source", src); put("comic_id", id); put("offset", offset) })
        return KomikModels.parseMore(o)
    }
}
