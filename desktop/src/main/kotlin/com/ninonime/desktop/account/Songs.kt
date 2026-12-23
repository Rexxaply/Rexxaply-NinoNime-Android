package com.ninonime.desktop.account

import com.ninonime.app.data.ApiError
import com.ninonime.app.data.ItunesTrack
import com.ninonime.app.data.ProfileSong
import com.ninonime.app.data.StickerConfig
import com.ninonime.desktop.music.SongFiles
import java.io.File
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.put
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

/** Berkas lagu di PC yang sudah diperiksa dan boleh diunggah. */
class OwnSong(val file: File, val mime: String, val ms: Long)

/** Musik Profil milik akun ini; urutan simpan dan hapusnya sama dengan di HP (ProfileMusic). */
internal object Songs {
    const val MAX_BYTES = 8_000_000L
    val ENDS = arrayOf("mp3", "m4a", "mp4", "ogg", "opus", "wav")
    private const val COVER_MAX = 140_000

    private suspend fun save(s: ProfileSong?) {
        Profiles.call("nn_profile_music_set", "Lagu belum tersimpan.") {
            put("p_url", JsonPrimitive(s?.url)); put("p_title", s?.title.orEmpty()); put("p_artist", s?.artist.orEmpty()); put("p_artwork", s?.artwork.orEmpty()); put("p_start_ms", s?.startMs ?: 0)
        }
        Profiles.me = Profiles.me?.copy(song = s)
    }

    suspend fun itunes(t: ItunesTrack, old: ProfileSong?) {
        save(ProfileSong(t.previewUrl, t.title, t.artist, t.artwork.replace("100x100", "300x300")))
        Upload.removeSongs(); Upload.remove(old?.artwork)
    }

    suspend fun check(f: File): OwnSong {
        val mime = when (f.extension.lowercase()) { "mp3" -> "audio/mpeg"; "m4a", "mp4" -> "audio/mp4"; "ogg", "opus" -> "audio/ogg"; "wav" -> "audio/wav"; else -> throw ApiError("Format lagu belum didukung. Pakai MP3, M4A, OGG, atau WAV.") }
        if (f.length() > MAX_BYTES) throw ApiError("Lagu terlalu besar, maksimal 8 MB.")
        return OwnSong(f, mime, SongFiles.length(f))
    }

    suspend fun upload(a: OwnSong, title: String, artist: String, startMs: Int, cover: File?, old: ProfileSong?) {
        val raw = withContext(Dispatchers.IO) { a.file.readBytes() }
        if (raw.size > MAX_BYTES) throw ApiError("Lagu terlalu besar, maksimal 8 MB.")
        val art = cover?.let { putCover(it) }.orEmpty()
        val url = try { Upload.song(raw, a.mime) } catch (e: Exception) { Upload.remove(art); throw e }
        // gagal disimpan: hanya berkas yang baru dibuang, lagu lama yang masih dipakai profil tetap utuh
        try { save(ProfileSong(url, title, artist, art, startMs)) } catch (e: Exception) { Upload.remove(url); Upload.remove(art); throw e }
        if (old != null) { if (old.url != url) Upload.remove(old.url); if (old.artwork != art) Upload.remove(old.artwork) }
    }

    /** Bagian yang diputar dari lagu unggahan, tanpa mengunggah ulang. */
    suspend fun start(s: ProfileSong, startMs: Int) = save(s.copy(startMs = startMs))

    /** Foto single lagu unggahan; [f] null = dihapus. */
    suspend fun cover(s: ProfileSong, f: File?) {
        val art = f?.let { putCover(it) }.orEmpty()
        try { save(s.copy(artwork = art)) } catch (e: Exception) { Upload.remove(art); throw e }
        Upload.remove(s.artwork)
    }

    suspend fun clear(old: ProfileSong) { save(null); Upload.removeSongs(); Upload.remove(old.artwork) }

    private suspend fun putCover(f: File): String {
        if (f.length() > 30L * 1024 * 1024) throw ApiError("Fotonya terlalu besar, paling besar 30 MB.")
        return StickerConfig.url(Upload.webp(withContext(Dispatchers.IO) { square(f.readBytes()) }, "cover"))
    }

    /** Persegi dari tengah, paling lebar 480 px dan paling besar 140 KB, sama dengan di HP. */
    internal fun square(b: ByteArray): ByteArray = runCatching {
        Image.makeFromEncoded(b).use { img ->
            val side = min(img.width, img.height).toFloat()
            for (px in intArrayOf(480, 360, 280)) {
                val to = min(px, side.toInt()).coerceAtLeast(1)
                Surface.makeRasterN32Premul(to, to).use { s ->
                    s.canvas.drawImageRect(img, Rect.makeXYWH((img.width - side) / 2, (img.height - side) / 2, side, side), Rect.makeWH(to.toFloat(), to.toFloat()), FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true)
                    s.makeImageSnapshot().use { snap -> for (q in intArrayOf(82, 70, 58, 46)) snap.encodeToData(EncodedImageFormat.WEBP, q)?.use { it.bytes }?.takeIf { it.size <= COVER_MAX }?.let { return@runCatching it } }
                }
            }
            null
        }
    }.getOrNull() ?: throw ApiError("Fotonya tidak bisa dibaca. Coba JPG, PNG, atau WebP.")
}
