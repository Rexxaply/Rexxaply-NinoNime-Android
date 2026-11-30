package com.ninonime.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * Stiker chat. Gambar disimpan di Cloudflare R2 lewat Worker perantara (folder cloudflare/sticker-worker):
 * kunci R2 tidak pernah ada di APK, Worker memeriksa token login Supabase. Katalog (watermark, pembuat, favorit)
 * ada di database (supabase/nn-chat2.sql).
 */
object StickerConfig {
    /** Worker ninonime-stickers (unggah, hapus, dan baca cadangan /s/<key>). Bukan rahasia. */
    const val API = "https://ninonime-stickers.rezadewa990.workers.dev"

    /**
     * Domain publik bucket R2. Kosong = gambar dibaca lewat Worker (/s/<key>, selalu jalan, di-cache 1 tahun di HP).
     * Sudah Active: gambar dibaca langsung dari bucket R2 lewat domain ini (tanpa memakai kuota Worker). Kosongkan untuk kembali ke Worker.
     */
    const val PUBLIC_BASE = "https://stiker.ninokuu.site"

    fun url(key: String) = if (PUBLIC_BASE.isEmpty()) "$API/s/$key" else "$PUBLIC_BASE/$key"
}

/** Satu stiker. [wm] = watermark, hanya tampil di lembar opsi saat stiker diketuk (tidak menempel di gambar). */
data class Sticker(val id: Long, val key: String, val wm: String, val uid: String, val owner: String, val mine: Boolean, val fav: Boolean) {
    val url: String get() = StickerConfig.url(key)
}

object Stickers {
    private val WEBP = "image/webp".toMediaType()

    private fun JsonObject.lng(k: String): Long? = (this[k] as? JsonPrimitive)?.longOrNull
    private fun of(o: JsonObject) = Sticker(
        o.lng("id") ?: 0L, o.str("key").orEmpty(), o.str("wm").orEmpty(), o.str("uid").orEmpty(), o.str("owner").orEmpty(),
        o.bool("mine"), o.bool("fav"),
    )
    private fun list(e: JsonElement?) = (e as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::of) }.orEmpty().filter { it.key.isNotEmpty() }

    /** Tab "Semua": terbaru dari semua pengguna, 60 per halaman. */
    suspend fun recent(before: Long? = null): List<Sticker> =
        list(Supa.rpc("nn_sticker_recent", buildJsonObject { if (before != null) put("p_before", before) }))

    /** Buatan satu pengguna; [uid] null = buatanku. */
    suspend fun byUser(uid: String? = null, before: Long? = null): List<Sticker> =
        list(Supa.rpc("nn_sticker_by_user", buildJsonObject {
            if (uid != null) put("p_user", uid)
            if (before != null) put("p_before", before)
        }))

    suspend fun favs(): List<Sticker> = list(Supa.rpc("nn_sticker_favs"))

    /** Mengembalikan pesan galat, atau null bila berhasil. */
    suspend fun setFav(key: String, on: Boolean): String? =
        Supa.rpc("nn_sticker_fav_set", buildJsonObject { put("p_key", key); put("p_on", on) }).obj()?.str("error")

    /** Info terbaru (watermark, pembuat, favorit). null = stiker sudah dihapus pembuatnya. */
    suspend fun info(key: String): Sticker? =
        Supa.rpc("nn_sticker_info", buildJsonObject { put("p_key", key) }).obj()?.let(::of)?.takeIf { it.key.isNotEmpty() }

    /** Hapus stiker milik sendiri: katalog dulu, lalu berkas di R2 (gagal hapus berkas tidak mengganggu). */
    suspend fun delete(key: String) {
        Supa.rpc("nn_sticker_delete", buildJsonObject { put("p_key", key) })
        removeFile(key)
    }

    private suspend fun removeFile(key: String) {
        val token = Supa.accessToken() ?: return
        withContext(Dispatchers.IO) {
            runCatching {
                Supa.http.newCall(Request.Builder().url("${StickerConfig.API}/object/$key").delete().header("Authorization", "Bearer $token").build())
                    .execute().close()
            }
        }
    }

    /**
     * Unggah [webp] ke R2 lewat Worker, lalu daftarkan ke katalog. [wm] kosong → server memakai "Ninokuu • username".
     * Melempar [ApiError] berisi pesan yang siap ditampilkan.
     */
    suspend fun create(webp: ByteArray, wm: String): Sticker {
        val token = Supa.accessToken() ?: throw ApiError("Masuk dulu untuk membuat stiker.")
        val key = withContext(Dispatchers.IO) {
            val req = Request.Builder().url("${StickerConfig.API}/upload").put(webp.toRequestBody(WEBP))
                .header("Authorization", "Bearer $token").build()
            val (code, text) = try {
                Supa.http.newCall(req).execute().use { it.code to it.body?.string().orEmpty() }
            } catch (e: IOException) { throw ApiError("Tidak ada koneksi, coba lagi.") }
            val j = runCatching { Supa.json.parseToJsonElement(text) as? JsonObject }.getOrNull()
            if (code !in 200..299) throw ApiError(j?.str("error") ?: "Gagal mengunggah stiker (HTTP $code).")
            j?.str("key") ?: throw ApiError("Gagal mengunggah stiker.")
        }
        val o = try {
            Supa.rpc("nn_sticker_add", buildJsonObject { put("p_key", key); put("p_wm", wm.trim()) }).obj()
        } catch (e: Exception) { removeFile(key); throw e }
        o?.str("error")?.let { removeFile(key); throw ApiError(it) }
        return o?.let(::of)?.takeIf { it.key.isNotEmpty() } ?: throw ApiError("Gagal menyimpan stiker.")
    }
}
