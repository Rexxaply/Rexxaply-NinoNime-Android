package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** Status simpan satu anime: [saved] = ♡ Simpan, [notify] = lonceng episode baru. */
data class SavedState(val saved: Boolean = false, val notify: Boolean = false)

data class Notif(val id: Long, val title: String, val body: String, val animeId: Int?, val episode: Int?, val cover: String, val read: Boolean, val at: Long?)

/** Komentar anime/episode atau pesan chat publik. [replyTo] = id pesan yang dibalas (+ nama & isi singkatnya). */
data class Comment(
    val id: Long, val body: String, val name: String, val at: Long?, val mine: Boolean,
    val replyTo: Long? = null, val replyName: String = "", val replyBody: String? = null,
    /** Foto profil Ninokuu (alamat lengkap) atau kosong; [verified] = centang profil. */
    val avatar: String = "", val verified: Boolean = false,
    /** Komentar utama: jumlah balasannya. Balasan: [rootId] = komentar utama utasnya. */
    val replies: Int = 0, val rootId: Long? = null,
)

/** Komentar terbaru untuk Beranda: [episode] 0 = komentar anime, [total] = jumlah komentar di ruang itu. */
data class RecentComment(
    val id: Long, val body: String, val name: String, val at: Long?, val animeId: Int, val episode: Int,
    val title: String, val cover: String, val total: Int,
)

/** Lompatan dari daftar komentar Beranda ke ruang komentar di Info anime (dibaca sekali oleh DetailScreen). */
object CommentJump {
    private var anime: Int? = null
    private var ep = 0
    fun set(animeId: Int, episode: Int) { anime = animeId; ep = episode }
    fun take(animeId: Int): Int? = if (anime == animeId) ep.also { anime = null } else null
}

/**
 * Simpan (♡) + lonceng, kotak notifikasi, dan komentar. Semua lewat fungsi RPC di supabase/nn-social.sql
 * (tabel tertutup untuk akses langsung). Bila SQL belum dijalankan di server, panggilan melempar [ApiError] dan layar menampilkan pesannya.
 */
object Social {
    /** Jumlah notifikasi belum dibaca (titik merah di lonceng dekat logo). */
    var unread by mutableIntStateOf(0)
        private set

    /** Foto profil sendiri (profil Ninokuu) untuk kolom komentar; "" = belum ada/ belum dimuat. */
    var myAvatar by mutableStateOf("")
        private set

    suspend fun refreshMyAvatar() {
        val id = Supa.session?.userId ?: return
        runCatching { Supa.rest("profiles?id=eq.$id&select=avatar_path").firstObj()?.str("avatar_path") }.getOrNull()
            ?.takeIf { it.isNotBlank() }?.let { myAvatar = Supa.publicUrl("avatars", it) }
    }

    /** Komentar terbaru terakhir yang dimuat (Beranda langsung tampil saat dibuka lagi). */
    var recentCache: List<RecentComment>? = null

    private fun JsonObject.lng(k: String): Long? = (this[k] as? JsonPrimitive)?.longOrNull
    private fun JsonObject.int(k: String): Int? = (this[k] as? JsonPrimitive)?.intOrNull
    private fun rows(e: kotlinx.serialization.json.JsonElement?): List<JsonObject> = (e as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    private fun stateOf(o: JsonObject?) = SavedState(o?.bool("saved") == true, o?.bool("notify") == true)

    // ---------- Simpan & lonceng ----------
    suspend fun savedState(animeId: Int): SavedState = stateOf(Supa.rpc("nn_saved_state", buildJsonObject { put("p_anime", animeId) }).obj())

    suspend fun save(a: Anime, notify: Boolean? = null): SavedState = stateOf(
        Supa.rpc("nn_save_anime", buildJsonObject {
            put("p_anime", a.id); put("p_title", a.title); put("p_cover", a.cover)
            if (notify != null) put("p_notify", notify)
        }).obj(),
    )

    suspend fun unsave(animeId: Int): SavedState = stateOf(Supa.rpc("nn_unsave_anime", buildJsonObject { put("p_anime", animeId) }).obj())

    // ---------- Notifikasi ----------
    suspend fun notifs(): List<Notif> {
        val o = Supa.rpc("nn_notifs").obj()
        unread = o?.int("unread") ?: 0
        return rows(o?.get("items")).map {
            Notif(
                it.lng("id") ?: 0L, it.str("title").orEmpty(), it.str("body").orEmpty(), it.int("anime_id"), it.int("episode"),
                it.str("cover").orEmpty(), it.bool("read"), it.str("created_at")?.let(::isoMs),
            )
        }
    }

    /** Ambil hanya jumlah belum dibaca (dipanggil saat Beranda tampil); diam-diam gagal bila server belum siap. */
    suspend fun refreshUnread() { runCatching { unread = Supa.rpc("nn_notifs").obj()?.int("unread") ?: 0 } }

    suspend fun markAllRead() { Supa.rpc("nn_notifs_read"); unread = 0 }
    suspend fun deleteNotif(id: Long?) { Supa.rpc("nn_notif_delete", buildJsonObject { if (id != null) put("p_id", id) }) }

    // ---------- Komentar ----------
    /** [episode] 0 = komentar anime; ≥1 = komentar episode itu. [before] = id terkecil yang sudah dimuat. */
    suspend fun comments(animeId: Int, episode: Int, before: Long? = null): List<Comment> =
        rows(Supa.rpc("nn_comment_list", buildJsonObject {
            put("p_anime", animeId); put("p_episode", episode); if (before != null) put("p_before", before)
        })).map(::commentOf)

    private fun commentOf(it: JsonObject) = Comment(
        it.lng("id") ?: 0L, it.str("body").orEmpty(), it.str("name").orEmpty(), it.str("created_at")?.let(::isoMs), it.bool("mine"),
        it.lng("reply_to"), it.str("reply_name").orEmpty(), it.str("reply_body"),
        it.str("avatar")?.takeIf { p -> p.isNotBlank() }?.let { p -> Supa.publicUrl("avatars", p) }.orEmpty(), it.bool("verified"),
        it.int("replies") ?: 0, it.lng("root_id"),
    )

    /** Semua balasan satu komentar utama, lama → baru (utas ala Instagram). */
    suspend fun commentReplies(rootId: Long): List<Comment> =
        rows(Supa.rpc("nn_comment_replies", buildJsonObject { put("p_root", rootId) })).map(::commentOf)

    /** Komentar terbaru dari semua anime & episode (bagian "Komentar" di paling bawah Beranda). */
    suspend fun recentComments(limit: Int = 10): List<RecentComment> =
        rows(Supa.rpc("nn_comment_recent", buildJsonObject { put("p_limit", limit) })).map {
            RecentComment(
                it.lng("id") ?: 0L, it.str("body").orEmpty(), it.str("name").orEmpty(), it.str("created_at")?.let(::isoMs),
                it.int("anime_id") ?: 0, it.int("episode") ?: 0, it.str("title").orEmpty(), it.str("cover").orEmpty(), it.int("total") ?: 1,
            )
        }

    /** Jumlah komentar per ruang: kunci 0 = anime, 1.. = episode. */
    suspend fun commentCounts(animeId: Int): Map<Int, Int> {
        val o = Supa.rpc("nn_comment_counts", buildJsonObject { put("p_anime", animeId) }).obj() ?: return emptyMap()
        return o.entries.mapNotNull { (k, v) -> k.toIntOrNull()?.let { n -> ((v as? JsonPrimitive)?.intOrNull)?.let { c -> n to c } } }.toMap()
    }

    /** Kirim komentar. Mengembalikan pesan galat dari server (mis. jeda 5 detik), atau null bila berhasil. */
    suspend fun addComment(a: Anime, episode: Int, body: String, replyTo: Long? = null): String? =
        Supa.rpc("nn_comment_add", buildJsonObject {
            put("p_anime", a.id); put("p_episode", episode); put("p_body", body.trim())
            if (a.title.isNotEmpty()) put("p_title", a.title)
            if (a.cover.isNotEmpty()) put("p_cover", a.cover)
            if (replyTo != null) put("p_reply", replyTo)
        }).obj()?.str("error")

    suspend fun deleteComment(id: Long) { Supa.rpc("nn_comment_delete", buildJsonObject { put("p_id", id) }) }

    // ---------- Chat publik ----------
    /** Pesan chat urut lama → baru. [after] = ambil yang lebih baru dari id ini; [before] = pesan lama. */
    suspend fun chat(after: Long? = null, before: Long? = null): List<Comment> =
        rows(Supa.rpc("nn_chat_list", buildJsonObject {
            if (after != null) put("p_after", after); if (before != null) put("p_before", before)
        })).map(::commentOf)

    suspend fun sendChat(body: String, replyTo: Long? = null): String? =
        Supa.rpc("nn_chat_add", buildJsonObject { put("p_body", body.trim()); if (replyTo != null) put("p_reply", replyTo) }).obj()?.str("error")

    suspend fun deleteChat(id: Long) { Supa.rpc("nn_chat_delete", buildJsonObject { put("p_id", id) }) }
}
