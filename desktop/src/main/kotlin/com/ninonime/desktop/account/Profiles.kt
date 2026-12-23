package com.ninonime.desktop.account

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.BannerRules
import com.ninonime.app.data.ProfileSong
import com.ninonime.app.data.Supa
import com.ninonime.app.data.bool
import com.ninonime.app.data.obj
import com.ninonime.app.data.str
import com.ninonime.desktop.images.Clips
import java.io.File
import java.net.URLDecoder
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

/** Tontonan terakhir yang tampil di profil. */
data class LastWatch(val title: String, val cover: String, val episode: Int)

/** Bagian profil yang dilihat orang lain, di luar nama, foto, dan level. [video] = banner video; bila ada, menggantikan [banner]. */
data class ProfileInfo(
    val bio: String = "", val banner: String = "", val primary: String? = null, val accent: String? = null, val historyPublic: Boolean = true,
    val verified: Boolean = false, val joined: String = "", val streak: Int? = null, val last: LastWatch? = null, val video: String = "",
    val song: ProfileSong? = null,
) {
    /** Yang tampil di banner; ImageStore memberi satu gambar diam untuk video. */
    val art: String get() = video.ifEmpty { banner }
}

/** Halaman profil milik akun ini; tabel dan aturannya sama dengan Edit Profil di HP. */
object Profiles {
    const val BIO_MAX = 160
    private const val BANNER_W = 960
    private const val MAX = 30L * 1024 * 1024
    var me by mutableStateOf<ProfileInfo?>(null); internal set
    private var user: String? = null

    suspend fun load() {
        val uid = Supa.session?.userId ?: return
        if (user != uid) { me = null; user = uid }
        me = read(fetch(null))
    }

    /** Profil publik [uid]; null = milik sendiri. */
    internal suspend fun fetch(uid: String?): JsonObject = call("nn_public_profile", "Profil belum bisa dimuat.") { if (uid != null) put("p_user", uid) }

    internal fun read(o: JsonObject): ProfileInfo {
        val last = (o["last"] as? JsonObject)?.let { LastWatch(it.str("title").orEmpty(), it.str("cover").orEmpty(), (it["episode"] as? JsonPrimitive)?.intOrNull ?: 0) }
        return ProfileInfo(
            o.str("bio").orEmpty(), o.str("banner")?.takeIf { it.isNotBlank() }?.let { Supa.publicUrl("avatars", it) }.orEmpty(), o.str("primary_color"), o.str("accent_color"),
            (o["history_public"] as? JsonPrimitive)?.content != "false", o.bool("verified"), o.str("joined").orEmpty().take(10), (o["streak"] as? JsonPrimitive)?.intOrNull, last?.takeIf { it.title.isNotBlank() }, o.str("banner_video").orEmpty().takeIf(Clips::owns).orEmpty(),
            o.str("music_url")?.takeIf { it.isNotBlank() }?.let { ProfileSong(it, o.str("music_title").orEmpty(), o.str("music_artist").orEmpty(), o.str("music_artwork").orEmpty(), (o["music_start_ms"] as? JsonPrimitive)?.intOrNull ?: 0) },
        )
    }

    internal suspend fun call(fn: String, fail: String, args: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit): JsonObject {
        val r = Supa.rpc(fn, buildJsonObject(args)).obj()
        if (r == null || !r.bool("ok")) throw ApiError(r?.str("error") ?: fail)
        return r
    }

    suspend fun bio(text: String) { call("nn_set_bio", "Bio belum tersimpan.") { put("p_bio", text.trim()) }; me = me?.copy(bio = text.trim()) }
    suspend fun history(public: Boolean) { call("nn_set_history_public", "Pengaturan riwayat belum tersimpan.") { put("p_public", public) }; me = me?.copy(historyPublic = public) }
    /** Keduanya null = warna bawaan. */
    suspend fun colors(primary: String?, accent: String?) {
        call("nn_profile_theme_set", "Warna profil belum tersimpan.") { if (primary != null) put("p_primary", primary); if (accent != null) put("p_accent", accent) }
        me = me?.copy(primary = primary, accent = accent)
    }

    /** Dipotong 16:9 dari tengah, lebar paling besar 960 px, sama dengan di HP. */
    internal fun wide(b: ByteArray): ByteArray = runCatching {
        Image.makeFromEncoded(b).use { img ->
            val h = min(img.height.toFloat(), img.width * 9f / 16f); val w = min(img.width.toFloat(), h * 16f / 9f)
            val toW = min(BANNER_W, w.toInt()).coerceAtLeast(1); val toH = (toW * h / w).toInt().coerceAtLeast(1)
            Surface.makeRasterN32Premul(toW, toH).use { out ->
                out.canvas.clear(0xFF141B27.toInt())
                out.canvas.drawImageRect(img, Rect.makeXYWH((img.width - w) / 2, (img.height - h) / 2, w, h), Rect.makeWH(toW.toFloat(), toH.toFloat()), FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true)
                out.makeImageSnapshot().use { it.encodeToData(EncodedImageFormat.JPEG, 72)!!.bytes }
            }
        }
    }.getOrElse { throw ApiError("Gambarnya tidak bisa dibaca. Coba JPG, PNG, WebP, atau GIF.") }

    suspend fun banner(f: File) {
        val uid = Supa.session?.userId ?: throw ApiError("Masuk dulu.")
        if (f.length() > MAX) throw ApiError("Gambarnya terlalu besar, paling besar 30 MB.")
        val raw = withContext(Dispatchers.IO) { f.readBytes() }; val gif = Upload.isGif(raw)
        if (gif && raw.size > BannerRules.MAX_BYTES) throw Upload.tooBig("GIF", raw.size.toLong(), BannerRules.MAX_BYTES)
        // GIF dipakai apa adanya supaya tetap bergerak; lainnya jadi JPEG 16:9
        val jpg = if (gif) null else withContext(Dispatchers.IO) { wide(raw) }
        val old = me?.banner.orEmpty(); val path = if (jpg == null) Upload.gif(raw, "banner") else "$uid/banner_${System.currentTimeMillis()}.jpg"
        if (jpg != null) Supa.storagePut("avatars", path, jpg, "image/jpeg")
        val url = Supa.publicUrl("avatars", path)
        try { call("nn_set_banner", "Banner belum tersimpan.") { put("p_path", path) } } catch (e: Exception) { drop(uid, url); throw e }
        me = me?.copy(banner = url); drop(uid, old)
        // video menimpa gambar di profil, jadi dilepas supaya gambar yang baru benar-benar tampil
        if (!me?.video.isNullOrEmpty()) removeVideo()
    }
    /** [f] = hasil pangkas: MP4 tanpa suara, paling lama 8 detik dan paling besar 15 MB. */
    suspend fun video(f: File) {
        val raw = withContext(Dispatchers.IO) { f.readBytes() }
        if (raw.size > BannerRules.MAX_BYTES) throw Upload.tooBig("Video", raw.size.toLong(), BannerRules.MAX_BYTES)
        val old = me?.video; val url = Upload.video(raw)
        try { saveVideo(url) } catch (e: Exception) { Upload.remove(url); throw e }
        me = me?.copy(video = url); if (old != url) Upload.remove(old)
    }
    private suspend fun removeVideo() { saveVideo(null); me = me?.copy(video = ""); Upload.removeVideos() }
    private suspend fun saveVideo(url: String?) { call("nn_set_banner_video", "Video banner belum tersimpan.") { put("p_url", JsonPrimitive(url)) } }

    suspend fun removeBanner() {
        if (!me?.video.isNullOrEmpty()) removeVideo()
        val uid = Supa.session?.userId ?: return; val old = me?.banner.orEmpty()
        if (old.isEmpty()) return
        call("nn_set_banner", "Banner belum terhapus.") { put("p_path", JsonPrimitive(null as String?)) }
        me = me?.copy(banner = ""); drop(uid, old)
    }
    private suspend fun drop(uid: String, url: String) {
        Upload.remove(url)
        val path = url.substringAfter("/object/public/avatars/", "").takeIf { it.startsWith("$uid/banner_") } ?: return
        runCatching { Supa.storageRemove("avatars", URLDecoder.decode(path, "UTF-8")) }
    }
}
