package com.ninonime.app.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream

/** Tontonan terakhir (nn_resume) yang tampil di kartu "Terakhir Ditonton" dan tab Riwayat. */
data class WatchItem(val animeId: Long, val category: String, val sourceId: String, val sourceKey: String, val title: String, val cover: String,
                     val episode: Int, val posMs: Long, val durMs: Long, val atMs: Long)

/** Satu bacaan terakhir Ninokuu (tabel history) untuk tab "Bacaan" di profil. */
data class ReadItem(val src: String, val id: String, val title: String, val cover: String, val chapter: String, val page: Int, val atMs: Long)

data class LikedAnime(val animeId: Long, val title: String, val eps: Int, val cover: String = "")
data class Activity(val liked: Int, val comments: Int, val replies: Int, val chats: Int, val likedList: List<LikedAnime>)

data class UserComment(val id: Long, val body: String, val createdAt: String, val animeId: Long, val episode: Int)

data class PublicProfile(
    val uid: String, val mine: Boolean, val name: String, val username: String, val bio: String, val avatar: String, val banner: String, val bannerVideo: String, val historyPublic: Boolean,
    val verified: Boolean, val exp: Long, val role: String, val frame: String, val streak: Int?, val joined: String,
    val last: WatchItem?, val song: ProfileSong?,
    val primaryColor: String? = null, val accentColor: String? = null,   // tema profil kustom (#RRGGBB), null = bawaan
)

/** Profil publik & edit profil (supabase/nn-profile-page.sql). Tanpa media sosial dan tanpa daftar teman. */
object PublicProfiles {
    private fun watch(o: JsonObject) = WatchItem(
        (o["anime_id"] as? JsonPrimitive)?.longOrNull ?: 0L, o.str("category") ?: "ANIME", o.str("source_id").orEmpty(), o.str("source_key").orEmpty(),
        o.str("title").orEmpty(), o.str("cover").orEmpty(), (o["episode"] as? JsonPrimitive)?.intOrNull ?: 0,
        (o["pos_ms"] as? JsonPrimitive)?.longOrNull ?: 0L, (o["dur_ms"] as? JsonPrimitive)?.longOrNull ?: 0L, (o["at_ms"] as? JsonPrimitive)?.longOrNull ?: 0L,
    )

    // Cache memori untuk profil ORANG LAIN: dibuka lagi dalam TTL tidak mengunduh ulang. Profil sendiri tak pernah di-cache
    // (selalu segar setelah Edit Profil / tontonan baru). Hilang saat aplikasi ditutup.
    private class Hit(val at: Long, val v: Any)
    private val memo = HashMap<String, Hit>()
    private const val TTL_MS = 5 * 60_000L
    private fun isOther(uid: String?) = uid != null && uid != Supa.session?.userId

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> cached(uid: String?, kind: String, fetch: suspend () -> T): T {
        if (!isOther(uid)) return fetch()
        val k = "$kind|$uid"
        synchronized(memo) { memo[k] }?.takeIf { System.currentTimeMillis() - it.at < TTL_MS }?.let { return it.v as T }
        return fetch().also { v -> synchronized(memo) { if (memo.size > 60) memo.clear(); memo[k] = Hit(System.currentTimeMillis(), v) } }
    }

    suspend fun load(uid: String?): PublicProfile = cached(uid, "p") { loadNet(uid) }

    private suspend fun loadNet(uid: String?): PublicProfile {
        val o = Supa.rpc("nn_public_profile", buildJsonObject { if (uid != null) put("p_user", uid) }) as? JsonObject
        if (o == null || !o.bool("ok")) throw ApiError(o?.str("error") ?: "Profil tidak bisa dimuat.")
        val song = o.str("music_url")?.takeIf { it.isNotBlank() }?.let {
            ProfileSong(it, o.str("music_title").orEmpty(), o.str("music_artist").orEmpty(), o.str("music_artwork").orEmpty(), (o["music_start_ms"] as? JsonPrimitive)?.intOrNull ?: 0)
        }
        return PublicProfile(
            uid = o.str("uid").orEmpty(), mine = o.bool("mine"), name = o.str("name").orEmpty().ifBlank { "pengguna" }, username = o.str("username").orEmpty(),
            bio = o.str("bio").orEmpty(), avatar = o.str("avatar")?.takeIf { it.isNotBlank() }?.let { Supa.publicUrl("avatars", it) }.orEmpty(),
            banner = o.str("banner")?.takeIf { it.isNotBlank() }?.let { Supa.publicUrl("avatars", it) }.orEmpty(),
            bannerVideo = o.str("banner_video").orEmpty(), historyPublic = (o["history_public"] as? JsonPrimitive)?.let { it.content != "false" } ?: true,
            verified = o.bool("verified"), exp = (o["exp"] as? JsonPrimitive)?.longOrNull ?: 0L, role = o.str("role") ?: "user", frame = o.str("frame") ?: "rank",
            streak = (o["streak"] as? JsonPrimitive)?.intOrNull, joined = o.str("joined").orEmpty().take(10),
            last = (o["last"] as? JsonObject)?.let(::watch), song = song,
            primaryColor = o.str("primary_color")?.takeIf { ProfileThemeMath.isHex(it) }, accentColor = o.str("accent_color")?.takeIf { ProfileThemeMath.isHex(it) },
        )
    }

    /** Ringkasan aktivitas untuk tab Overview (supabase/nn-profile-activity.sql). */
    suspend fun activity(uid: String): Activity = cached(uid, "a") { activityNet(uid) }

    private suspend fun activityNet(uid: String): Activity {
        val o = Supa.rpc("nn_profile_activity", buildJsonObject { put("p_user", uid) }) as? JsonObject
        if (o == null || !o.bool("ok")) throw ApiError(o?.str("error") ?: "Aktivitas tidak bisa dimuat.")
        fun n(k: String) = (o[k] as? JsonPrimitive)?.intOrNull ?: 0
        val list = (o["liked_list"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let { x ->
            LikedAnime((x["anime_id"] as? JsonPrimitive)?.longOrNull ?: 0L, x.str("title").orEmpty(), (x["eps"] as? JsonPrimitive)?.intOrNull ?: 0, x.str("cover").orEmpty()) } }.orEmpty()
        return Activity(n("liked"), n("comments"), n("replies"), n("chats"), list)
    }

    suspend fun comments(uid: String): List<UserComment> = cached(uid, "c") { commentsNet(uid) }

    private suspend fun commentsNet(uid: String): List<UserComment> =
        (Supa.rpc("nn_user_comments", buildJsonObject { put("p_user", uid); put("p_limit", 20) }) as? JsonArray)?.mapNotNull {
            (it as? JsonObject)?.let { c -> UserComment((c["id"] as? JsonPrimitive)?.longOrNull ?: 0L, c.str("body").orEmpty(), c.str("created_at").orEmpty().take(10),
                (c["anime_id"] as? JsonPrimitive)?.longOrNull ?: 0L, (c["episode"] as? JsonPrimitive)?.intOrNull ?: 0) }
        }.orEmpty()

    suspend fun recent(uid: String): List<WatchItem> = cached(uid, "r") { recentNet(uid) }

    private suspend fun recentNet(uid: String): List<WatchItem> =
        (Supa.rpc("nn_user_recent_watch", buildJsonObject { put("p_user", uid); put("p_limit", 10) }) as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::watch) }.orEmpty()

    private fun readOf(o: JsonObject) = ReadItem(
        o.str("source").orEmpty(), o.str("comic_id").orEmpty(), o.str("title").orEmpty(), com.ninonime.app.data.komik.KomikImg.direct(o.str("cover").orEmpty()),
        o.str("chapter").orEmpty(), (o["page"] as? JsonPrimitive)?.intOrNull ?: 1, com.ninonime.app.data.komik.KomikTime.epochMs(o.str("read_at").orEmpty()) ?: 0L,
    )

    /** Bacaan terakhir. Milik sendiri dibaca langsung dari tabel history; orang lain lewat nn_user_recent_read (supabase/nn-profile-bacaan.sql). */
    suspend fun recentRead(uid: String, mine: Boolean): List<ReadItem> =
        if (mine) (Supa.rest("history?select=source,comic_id,title,cover,chapter,page,read_at&order=read_at.desc&limit=10") as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::readOf) }.orEmpty()
        else cached(uid, "b") { (Supa.rpc("nn_user_recent_read", buildJsonObject { put("p_user", uid); put("p_limit", 10) }) as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::readOf) }.orEmpty() }

    /** Simpan tema profil milik sendiri (supabase/nn-profile-theme.sql). null/kosong pada keduanya = kembali ke bawaan. */
    suspend fun setTheme(primary: String?, accent: String?) {
        val r = Supa.rpc("nn_profile_theme_set", buildJsonObject {
            if (primary != null) put("p_primary", primary)
            if (accent != null) put("p_accent", accent)
        }) as? JsonObject
        if (r == null || !r.bool("ok")) throw ApiError(r?.str("error") ?: "Gagal menyimpan tema.")
    }

    /** Tampilkan / sembunyikan riwayat tontonan (dan "Terakhir Ditonton") dari profil publik. */
    suspend fun setHistoryPublic(on: Boolean) {
        val r = Supa.rpc("nn_set_history_public", buildJsonObject { put("p_public", on) }) as? JsonObject
        if (r == null || !r.bool("ok")) throw ApiError(r?.str("error") ?: "Gagal menyimpan pengaturan.")
    }

    /** uid pemilik pesan chat ("chat") atau komentar ("comment"); null bila tidak ditemukan. */
    suspend fun authorUid(kind: String, id: Long): String? =
        (Supa.rpc("nn_author_uid", buildJsonObject { put("p_kind", kind); put("p_id", id) }) as? JsonPrimitive)?.takeIf { it.isString }?.content

    suspend fun setBio(bio: String) {
        val r = Supa.rpc("nn_set_bio", buildJsonObject { put("p_bio", bio.trim()) }) as? JsonObject
        if (r == null || !r.bool("ok")) throw ApiError(r?.str("error") ?: "Gagal menyimpan bio.")
    }

    private fun oldBanner(uid: String, cur: String): String? =
        cur.substringAfter("/object/public/avatars/", "").takeIf { it.startsWith("$uid/banner_") }

    /** Hapus banner lama: berkas R2 (alamat penuh) atau berkas bucket avatars. */
    private suspend fun dropBanner(uid: String, cur: String) {
        if (cur.startsWith(StickerConfig.url(""))) Media.removeUrl(cur)
        else oldBanner(uid, cur)?.let { runCatching { Supa.storageRemove("avatars", java.net.URLDecoder.decode(it, "UTF-8")) } }
    }

    /** Potong 16:9 dari tengah, lebar maks 960 px, JPEG (hemat egress). Simpan di bucket avatars: <uid>/banner_<waktu>.jpg. */
    suspend fun setBanner(ctx: Context, uri: Uri, currentUrl: String) {
        val uid = Supa.session?.userId ?: throw ApiError("Masuk dulu.")
        val gif = ctx.contentResolver.getType(uri) == "image/gif"
        val bytes = withContext(Dispatchers.IO) {
            if (gif) {
                // GIF dipakai apa adanya supaya tetap bergerak (maks sama dengan video banner)
                val raw = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw ApiError("GIF tidak bisa dibaca.")
                if (raw.size > ProfileMusic.BANNER_MAX_BYTES) throw ApiError("GIF terlalu besar (${"%.1f".format(raw.size / 1_000_000f)} MB). Maksimal ${ProfileMusic.BANNER_MAX_BYTES / 1_000_000} MB.")
                raw
            } else {
                val bmp = Media.loadBitmap(ctx, uri, 1600) ?: throw ApiError("Foto tidak bisa dibaca.")
                val h = minOf(bmp.height, (bmp.width * 9f / 16f).toInt()); val w = minOf(bmp.width, (h * 16f / 9f).toInt())
                val crop = Bitmap.createBitmap(bmp, (bmp.width - w) / 2, (bmp.height - h) / 2, w, h)
                val out = if (w > 960) Bitmap.createScaledBitmap(crop, 960, (960f * h / w).toInt().coerceAtLeast(1), true) else crop
                ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, 72, it) }.toByteArray()
            }
        }
        // GIF → R2 (alamat penuh, tanpa egress Supabase); JPEG tetap di bucket avatars
        val path = if (gif) Media.putGif(bytes, "banner") else "$uid/banner_${System.currentTimeMillis()}.jpg"
        if (!gif) Supa.storagePut("avatars", path, bytes, "image/jpeg")
        try {
            val r = Supa.rpc("nn_set_banner", buildJsonObject { put("p_path", path) }) as? JsonObject
            if (r == null || !r.bool("ok")) throw ApiError(r?.str("error") ?: "Gagal menyimpan banner.")
        } catch (e: Exception) { if (gif) Media.removeUrl(path) else Supa.storageRemove("avatars", path); throw e }
        dropBanner(uid, currentUrl)
    }

    private suspend fun rpcBannerVideo(url: String?) {
        val r = Supa.rpc("nn_set_banner_video", buildJsonObject { put("p_url", JsonPrimitive(url)) }) as? JsonObject
        if (r == null || !r.bool("ok")) throw ApiError(r?.str("error") ?: "Gagal menyimpan banner video.")
    }

    /** Banner video hasil pangkas (MP4 ≤ 15 MB, tanpa audio): unggah → simpan alamat; bila simpan gagal, hapus unggahan. */
    suspend fun setBannerVideoFile(file: java.io.File, prevUrl: String? = null) {
        val bytes = withContext(Dispatchers.IO) { file.readBytes() }
        val url = ProfileMusic.uploadBannerBytes(bytes)
        // simpan gagal → buang hanya video baru (video lama yang masih dipakai profil tetap ada); berhasil → buang video lama
        try { rpcBannerVideo(url) } catch (e: Exception) { ProfileMusic.removeFile(url); throw e }
        if (prevUrl != url) ProfileMusic.removeFile(prevUrl)
    }

    suspend fun removeBannerVideo() { rpcBannerVideo(null); ProfileMusic.removeBannerVideoFile() }

    suspend fun removeBanner(currentUrl: String) {
        val uid = Supa.session?.userId ?: return
        val r = Supa.rpc("nn_set_banner", buildJsonObject { put("p_path", JsonPrimitive(null as String?)) }) as? JsonObject
        if (r == null || !r.bool("ok")) throw ApiError(r?.str("error") ?: "Gagal menghapus banner.")
        dropBanner(uid, currentUrl)
    }
}
