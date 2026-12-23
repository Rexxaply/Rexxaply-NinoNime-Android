package com.ninonime.desktop.account

import com.ninonime.app.data.ApiError
import com.ninonime.app.data.MusicConfig
import com.ninonime.app.data.StickerConfig
import com.ninonime.app.data.Supa
import com.ninonime.app.data.str
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Unggah dan hapus GIF, video, dan lagu profil lewat server yang sama dengan HP (Media dan ProfileMusic di sana). */
internal object Upload {
    // batasnya lebih longgar dari HP: banner 15 MB di internet rumah bisa makan waktu lebih dari satu menit
    private val http by lazy { Supa.http.newBuilder().writeTimeout(60, TimeUnit.SECONDS).callTimeout(4, TimeUnit.MINUTES).build() }

    fun isGif(b: ByteArray) = b.size > 6 && String(b, 0, 4, Charsets.US_ASCII) == "GIF8"
    fun tooBig(what: String, size: Long, max: Long) = ApiError("$what terlalu besar (${"%.1f".format(size / 1_000_000f)} MB). Maksimal ${max / 1_000_000} MB.")

    /** [kind] = "avatar" atau "banner"; mengembalikan alamat publiknya. */
    suspend fun gif(b: ByteArray, kind: String): String = StickerConfig.url(send("${StickerConfig.API}/upload?kind=$kind", b, "image/gif").str("key") ?: throw ApiError("Unggahan belum berhasil."))
    suspend fun video(b: ByteArray): String = send("${MusicConfig.API}/banner", b, "video/mp4").let { o -> o.str("url") ?: o.str("key")?.let { "${MusicConfig.PUBLIC_BASE}/$it" } ?: throw ApiError("Unggahan belum berhasil.") }

    suspend fun song(b: ByteArray, mime: String): String = send("${MusicConfig.API}/upload", b, mime).let { o -> o.str("url") ?: o.str("key")?.let { "${MusicConfig.PUBLIC_BASE}/$it" } ?: throw ApiError("Unggahan belum berhasil.") }

    /** Foto chat ("chat"), foto komentar ("comment"), stiker ("sticker"), atau foto single ("cover"); mengembalikan nama berkasnya. */
    suspend fun webp(b: ByteArray, kind: String): String = send("${StickerConfig.API}/upload?kind=$kind", b, "image/webp").str("key") ?: throw ApiError("Unggahan belum berhasil.")
    suspend fun removeKey(key: String) = delete("${StickerConfig.API}/object/$key")

    /** Alamat selain milik server unggahan diabaikan, begitu juga kegagalannya: berkas yang tertinggal tidak berbahaya. */
    suspend fun remove(url: String?) {
        val to = when {
            url.isNullOrEmpty() -> return
            url.startsWith(StickerConfig.url("")) -> "${StickerConfig.API}/object/${url.removePrefix(StickerConfig.url(""))}"
            url.startsWith("${MusicConfig.PUBLIC_BASE}/b/") || url.startsWith("${MusicConfig.PUBLIC_BASE}/m/") -> "${MusicConfig.API}/object/${url.removePrefix("${MusicConfig.PUBLIC_BASE}/")}"
            else -> return
        }
        delete(to)
    }
    suspend fun removeVideos() = delete("${MusicConfig.API}/banner")
    suspend fun removeSongs() = delete("${MusicConfig.API}/mine")

    private suspend fun delete(to: String) {
        val token = Supa.accessToken() ?: return
        withContext(Dispatchers.IO) { runCatching { http.newCall(Request.Builder().url(to).delete().header("Authorization", "Bearer $token").build()).execute().close() } }
    }
    private suspend fun send(to: String, b: ByteArray, mime: String): JsonObject {
        val token = Supa.accessToken() ?: throw ApiError("Masuk dulu.")
        val (code, text) = withContext(Dispatchers.IO) {
            try { http.newCall(Request.Builder().url(to).put(b.toRequestBody(mime.toMediaType())).header("Authorization", "Bearer $token").build()).execute().use { it.code to it.body?.string().orEmpty() } }
            catch (e: IOException) { throw ApiError("Server unggahan tidak terjangkau. Periksa koneksi internetmu, lalu ulangi.") }
        }
        val o = runCatching { Supa.json.parseToJsonElement(text) as? JsonObject }.getOrNull()
        if (code !in 200..299) throw ApiError(o?.str("error") ?: "Unggahan belum berhasil (HTTP $code).")
        return o ?: throw ApiError("Unggahan belum berhasil.")
    }
}
