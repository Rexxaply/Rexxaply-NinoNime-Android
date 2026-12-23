package com.ninonime.app.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.ninonime.app.data.Media.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

/** Lagu profil milik pengguna (kolom nn_profiles.profile_music_*). [startMs] = titik mulai putar; diputar maks 30 detik. */
data class ProfileSong(val url: String, val title: String, val artist: String, val artwork: String, val startMs: Int = 0)

/** Hasil pencarian iTunes (preview 30 detik). */
data class ItunesTrack(val title: String, val artist: String, val artwork: String, val previewUrl: String)

/** Berkas lagu yang dipilih dari HP, sudah dicek. */
class PickedAudio(val uri: Uri, val mime: String, val bytes: Long, val durationMs: Long)

/** Lagu profil: unggah ke R2 lewat Worker musik (supabase/nn-profile-music.sql + cloudflare/music-worker), pencarian iTunes, simpan lewat RPC. */
object ProfileMusic {
    const val API = MusicConfig.API
    const val PUBLIC_BASE = MusicConfig.PUBLIC_BASE
    const val MAX_BYTES = 8_000_000L
    const val CLIP_MS = 30_000

    private val OK_MIME = setOf("audio/mpeg", "audio/mp4", "audio/m4a", "audio/x-m4a", "audio/ogg", "audio/wav", "audio/x-wav")

    private fun mimeOf(ctx: Context, uri: Uri): String {
        val m = ctx.contentResolver.getType(uri).orEmpty().lowercase()
        if (m in OK_MIME) return m
        if (m == "audio/mp3") return "audio/mpeg"
        if (m == "audio/aac" || m == "audio/x-aac") return "audio/mp4"
        if (m == "audio/vorbis" || m == "application/ogg") return "audio/ogg"
        val n = uri.lastPathSegment.orEmpty().lowercase()
        return when {
            n.endsWith(".mp3") -> "audio/mpeg"
            n.endsWith(".m4a") || n.endsWith(".mp4") -> "audio/mp4"
            n.endsWith(".ogg") || n.endsWith(".opus") -> "audio/ogg"
            n.endsWith(".wav") -> "audio/wav"
            else -> m
        }
    }

    /** Cek jenis, ukuran (≤ 8 MB) dan durasi. Melempar [ApiError] berpesan bila tidak layak. */
    suspend fun check(ctx: Context, uri: Uri): PickedAudio = withContext(Dispatchers.IO) {
        val mime = mimeOf(ctx, uri)
        if (mime !in OK_MIME) throw ApiError("Format lagu belum didukung. Pakai MP3, M4A, OGG atau WAV.")
        val size = Media.sizeOf(ctx, uri)
        if (size > MAX_BYTES) throw ApiError("Lagu terlalu besar, maksimal 8 MB.")
        var dur = 0L
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, uri)
            dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            throw ApiError("Lagu tidak bisa dibaca.")
        } finally { runCatching { r.release() } }
        if (dur <= 0L) throw ApiError("Durasi lagu tidak terbaca.")
        PickedAudio(uri, mime, size, dur)
    }

    /** Unggah ke R2. Mengembalikan alamat publik lagu. */
    suspend fun upload(ctx: Context, a: PickedAudio): String {
        val token = Supa.accessToken() ?: throw ApiError("Masuk dulu untuk mengunggah.")
        val bytes = withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(a.uri)?.use { it.readBytes() } }
            ?: throw ApiError("Lagu tidak bisa dibaca.")
        if (bytes.size > MAX_BYTES) throw ApiError("Lagu terlalu besar, maksimal 8 MB.")
        val req = Request.Builder().url("$API/upload").put(bytes.toRequestBody(a.mime.toMediaType()))
            .header("Authorization", "Bearer $token").build()
        val (code, text) = try {
            Media.uploadHttp.newCall(req).await().use { r -> r.code to withContext(Dispatchers.IO) { r.body?.string().orEmpty() } }
        } catch (e: IOException) { throw ApiError("Server musik tidak terjangkau. Coba ganti jaringan lalu ulangi.") }
        val j = runCatching { Supa.json.parseToJsonElement(text) as? JsonObject }.getOrNull()
        if (code !in 200..299) throw ApiError(j?.str("error") ?: "Gagal mengunggah lagu (HTTP $code).")
        val key = j?.str("key")
        return j?.str("url") ?: if (key != null) "$PUBLIC_BASE/$key" else throw ApiError("Gagal mengunggah lagu.")
    }

    /** Hapus semua lagu unggahan milik sendiri di R2. Galat diabaikan (berkas yatim tidak berbahaya). */
    suspend fun removeMine() {
        val token = Supa.accessToken() ?: return
        withContext(Dispatchers.IO) {
            runCatching {
                Supa.http.newCall(Request.Builder().url("$API/mine").delete().header("Authorization", "Bearer $token").build()).execute().close()
            }
        }
    }

    /**
     * Hapus satu berkas milik sendiri di R2 musik berdasarkan alamat publiknya (lagu m/ atau video banner b/).
     * Worker menyimpan 2 berkas terbaru sebagai jaring pengaman; aplikasi menghapus yang lama setelah profil tersimpan. Galat diabaikan.
     */
    suspend fun removeFile(url: String?) {
        if (url.isNullOrBlank() || !url.startsWith("$PUBLIC_BASE/")) return
        val key = url.removePrefix("$PUBLIC_BASE/")
        if (!key.startsWith("m/") && !key.startsWith("b/")) return
        val token = Supa.accessToken() ?: return
        withContext(Dispatchers.IO) {
            runCatching { Supa.http.newCall(Request.Builder().url("$API/object/$key").delete().header("Authorization", "Bearer $token").build()).execute().close() }
        }
    }

    const val BANNER_MAX_BYTES = BannerRules.MAX_BYTES
    const val BANNER_MAX_MS = BannerRules.MAX_MS
    /** Video sumber yang boleh dipilih untuk dipangkas (hasil akhir tetap ≤ [BANNER_MAX_BYTES]). */
    const val BANNER_SOURCE_MAX = BannerRules.SOURCE_MAX

    /** Cek video banner: MP4, ≤ 15 MB, ≤ 8 detik. Melempar [ApiError] berpesan bila tidak layak. */
    suspend fun checkBannerVideo(ctx: Context, uri: Uri): Long = withContext(Dispatchers.IO) {
        val mime = ctx.contentResolver.getType(uri).orEmpty().lowercase()
        if (mime != "video/mp4") throw ApiError("Banner video harus berformat MP4.")
        val size = Media.sizeOf(ctx, uri)
        if (size > BANNER_MAX_BYTES) throw ApiError("Video terlalu besar (${"%.1f".format(size / 1_000_000f)} MB). Maksimal 8 MB.")
        var dur = 0L
        val r = MediaMetadataRetriever()
        try { r.setDataSource(ctx, uri); dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L }
        catch (e: Exception) { throw ApiError("Video tidak bisa dibaca.") }
        finally { runCatching { r.release() } }
        if (dur <= 0L) throw ApiError("Durasi video tidak terbaca.")
        if (dur > BANNER_MAX_MS + 500) throw ApiError("Video terlalu panjang, maksimal 8 detik.")
        dur
    }

    /** Unggah video banner (hasil pangkas) ke R2 (Worker menyisakan 2 terbaru). Mengembalikan alamat publik. */
    suspend fun uploadBannerBytes(bytes: ByteArray): String {
        val token = Supa.accessToken() ?: throw ApiError("Masuk dulu untuk mengunggah.")
        if (bytes.size > BANNER_MAX_BYTES) throw ApiError("Video terlalu besar (${"%.1f".format(bytes.size / 1_000_000f)} MB). Maksimal 15 MB.")
        val req = Request.Builder().url("$API/banner").put(bytes.toRequestBody("video/mp4".toMediaType())).header("Authorization", "Bearer $token").build()
        val (code, text) = try {
            Media.uploadHttp.newCall(req).await().use { r -> r.code to withContext(Dispatchers.IO) { r.body?.string().orEmpty() } }
        } catch (e: IOException) { throw ApiError("Server tidak terjangkau. Coba ganti jaringan lalu ulangi.") }
        val j = runCatching { Supa.json.parseToJsonElement(text) as? JsonObject }.getOrNull()
        if (code !in 200..299) throw ApiError(j?.str("error") ?: "Gagal mengunggah video (HTTP $code).")
        val key = j?.str("key")
        return j?.str("url") ?: if (key != null) "$PUBLIC_BASE/$key" else throw ApiError("Gagal mengunggah video.")
    }

    suspend fun removeBannerVideoFile() {
        val token = Supa.accessToken() ?: return
        withContext(Dispatchers.IO) {
            runCatching { Supa.http.newCall(Request.Builder().url("$API/banner").delete().header("Authorization", "Bearer $token").build()).execute().close() }
        }
    }

    private var trendCache: List<ItunesTrack> = emptyList()
    private var trendAt = 0L

    /** Lagu terpopuler di iTunes Indonesia (tangga lagu terbaru; diperbarui Apple tiap hari). Disimpan 6 jam di memori. */
    suspend fun trending(): List<ItunesTrack> = withContext(Dispatchers.IO) {
        if (trendCache.isNotEmpty() && System.currentTimeMillis() - trendAt < 6 * 3600_000L) return@withContext trendCache
        val url = "https://itunes.apple.com/id/rss/topsongs/limit=25/json"
        val body = Supa.http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw ApiError("Lagu trending gagal dimuat (HTTP ${r.code}).")
            r.body?.string().orEmpty()
        }
        val arr = JSONObject(body).optJSONObject("feed")?.optJSONArray("entry") ?: return@withContext emptyList()
        val out = buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val links = o.optJSONArray("link") ?: continue
                var preview = ""
                for (j in 0 until links.length()) {
                    val a = links.optJSONObject(j)?.optJSONObject("attributes") ?: continue
                    if (a.optString("rel") == "enclosure") { preview = a.optString("href"); break }
                }
                if (preview.isBlank()) continue
                val img = o.optJSONArray("im:image")?.optJSONObject(2)?.optString("label").orEmpty().replace("170x170bb", "100x100bb")
                add(ItunesTrack(o.optJSONObject("im:name")?.optString("label").orEmpty(), o.optJSONObject("im:artist")?.optString("label").orEmpty(), img, preview))
            }
        }
        if (out.isNotEmpty()) { trendCache = out; trendAt = System.currentTimeMillis() }
        out
    }

    /** Cari lagu di iTunes; hanya yang punya preview. */
    suspend fun search(query: String): List<ItunesTrack> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext emptyList()
        val url = "https://itunes.apple.com/search?term=" + URLEncoder.encode(q, "UTF-8") + "&media=music&limit=15"
        val body = Supa.http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw ApiError("Pencarian lagu gagal (HTTP ${r.code}).")
            r.body?.string().orEmpty()
        }
        val arr = JSONObject(body).optJSONArray("results") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val p = o.optString("previewUrl")
                if (p.isBlank()) continue
                add(ItunesTrack(o.optString("trackName"), o.optString("artistName"), o.optString("artworkUrl100"), p))
            }
        }
    }

    private suspend fun rpcSet(s: ProfileSong?) {
        val r = Supa.rpc("nn_profile_music_set", buildJsonObject {
            put("p_url", s?.url?.let { JsonPrimitive(it) } ?: JsonPrimitive(null as String?))
            put("p_title", s?.title.orEmpty()); put("p_artist", s?.artist.orEmpty()); put("p_artwork", s?.artwork.orEmpty())
            put("p_start_ms", s?.startMs ?: 0)
        }) as? JsonObject
        if (r == null || !r.bool("ok")) throw ApiError(r?.str("error") ?: "Gagal menyimpan lagu.")
    }

    /** Pilih lagu iTunes: simpan dulu, lalu hapus berkas unggahan lama. */
    suspend fun setItunes(t: ItunesTrack, prevArtwork: String? = null) {
        rpcSet(ProfileSong(t.previewUrl, t.title, t.artist, t.artwork.replace("100x100", "300x300"), 0))
        removeMine(); Media.removeUrl(prevArtwork)
    }

    /** Unggah lagu sendiri: unggah → simpan; bila simpan gagal, hapus unggahan baru. Setelah tersimpan, lagu & sampul lama dihapus. */
    suspend fun setUpload(ctx: Context, a: PickedAudio, title: String, artist: String, startMs: Int, cover: Uri? = null, prev: ProfileSong? = null) {
        val coverUrl = cover?.let { uploadCover(ctx, it) }.orEmpty()
        val url = try { upload(ctx, a) } catch (e: Exception) { Media.removeUrl(coverUrl); throw e }
        // simpan gagal → buang hanya berkas yang baru diunggah; lagu lama yang masih dipakai profil tetap utuh
        try { rpcSet(ProfileSong(url, title, artist, coverUrl, startMs)) }
        catch (e: Exception) { removeFile(url); Media.removeUrl(coverUrl); throw e }
        if (prev != null) {
            if (prev.url != url) removeFile(prev.url)
            if (prev.artwork != coverUrl) Media.removeUrl(prev.artwork)
        }
    }

    private suspend fun uploadCover(ctx: Context, uri: Uri): String {
        val bytes = Media.prepareCover(ctx, uri) ?: throw ApiError("Foto tidak bisa dibaca.")
        return Media.putCover(bytes)
    }

    /** Ganti (atau hapus bila [uri] null) foto single dari lagu unggahan yang sudah tersimpan. */
    suspend fun setCover(ctx: Context, song: ProfileSong, uri: Uri?) {
        val newUrl = uri?.let { uploadCover(ctx, it) }.orEmpty()
        try { rpcSet(song.copy(artwork = newUrl)) } catch (e: Exception) { Media.removeUrl(newUrl); throw e }
        Media.removeUrl(song.artwork)
    }

    /** Ubah titik mulai klip lagu unggahan yang sudah tersimpan (tanpa mengunggah ulang). */
    suspend fun setStart(song: ProfileSong, startMs: Int) = rpcSet(song.copy(startMs = startMs))

    /** Hapus lagu profil: kosongkan di profil dulu, lalu hapus berkas di R2. */
    suspend fun clear(prevArtwork: String? = null) { rpcSet(null); removeMine(); Media.removeUrl(prevArtwork) }
}
