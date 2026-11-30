package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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

data class Comment(val id: Long, val body: String, val name: String, val at: Long?, val mine: Boolean)

/**
 * Simpan (♡) + lonceng, kotak notifikasi, dan komentar. Semua lewat fungsi RPC di supabase/nn-social.sql
 * (tabel tertutup untuk akses langsung). Bila SQL belum dijalankan di server, panggilan melempar [ApiError] dan layar menampilkan pesannya.
 */
object Social {
    /** Jumlah notifikasi belum dibaca (titik merah di lonceng dekat logo). */
    var unread by mutableIntStateOf(0)
        private set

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
        })).map { Comment(it.lng("id") ?: 0L, it.str("body").orEmpty(), it.str("name").orEmpty(), it.str("created_at")?.let(::isoMs), it.bool("mine")) }

    /** Jumlah komentar per ruang: kunci 0 = anime, 1.. = episode. */
    suspend fun commentCounts(animeId: Int): Map<Int, Int> {
        val o = Supa.rpc("nn_comment_counts", buildJsonObject { put("p_anime", animeId) }).obj() ?: return emptyMap()
        return o.entries.mapNotNull { (k, v) -> k.toIntOrNull()?.let { n -> ((v as? JsonPrimitive)?.intOrNull)?.let { c -> n to c } } }.toMap()
    }

    /** Kirim komentar. Mengembalikan pesan galat dari server (mis. jeda 5 detik), atau null bila berhasil. */
    suspend fun addComment(animeId: Int, episode: Int, body: String): String? =
        Supa.rpc("nn_comment_add", buildJsonObject { put("p_anime", animeId); put("p_episode", episode); put("p_body", body.trim()) }).obj()?.str("error")

    suspend fun deleteComment(id: Long) { Supa.rpc("nn_comment_delete", buildJsonObject { put("p_id", id) }) }
}
