package com.ninonime.desktop.account

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.Supa
import com.ninonime.app.data.WatchEntry
import com.ninonime.app.data.bool
import com.ninonime.app.data.komik.KomikHistItem
import com.ninonime.app.data.obj
import com.ninonime.app.data.str
import com.ninonime.app.data.komik.KomikLibrary
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

enum class FeedTab(val label: String) { WATCH("Tontonan"), READ("Bacaan"), LIKED("Disukai"), COMMENTS("Komentar") }

/** Anime yang episodenya pernah disukai. */
data class Liked(val animeId: Int, val title: String, val cover: String, val eps: Int)
/** Komentar milik akun ini; [date] = tahun-bulan-tanggal. */
data class Said(val text: String, val date: String, val episode: Int)

/** Daftar di jendela profil, diambil saat tabnya dibuka. [other] null = akun ini, yang riwayatnya sudah ada di PC. */
class ProfileFeed(private val other: String? = null) {
    /** Hanya terisi untuk pengguna lain; milik sendiri dibaca dari riwayat PC. */
    var watched by mutableStateOf<List<WatchEntry>?>(null); internal set
    var read by mutableStateOf<List<KomikHistItem>?>(null); internal set
    var liked by mutableStateOf<List<Liked>?>(null); internal set
    var said by mutableStateOf<List<Said>?>(null); internal set
    var failed by mutableStateOf(false); internal set

    suspend fun need(tab: FeedTab) {
        val uid = other ?: Supa.session?.userId ?: return
        failed = false
        try {
            when (tab) {
                FeedTab.WATCH -> if (other != null && watched == null) watched = watches(Supa.rpc("nn_user_recent_watch", buildJsonObject { put("p_user", uid); put("p_limit", 10) }) as? JsonArray)
                FeedTab.READ -> if (other == null) { if (!KomikLibrary.loaded) KomikLibrary.refresh() } else if (read == null) read = reads(Supa.rpc("nn_user_recent_read", buildJsonObject { put("p_user", uid); put("p_limit", 10) }) as? JsonArray)
                FeedTab.LIKED -> if (liked == null) liked = likes(Supa.rpc("nn_profile_activity", buildJsonObject { put("p_user", uid) }).obj())
                FeedTab.COMMENTS -> if (said == null) said = comments(Supa.rpc("nn_user_comments", buildJsonObject { put("p_user", uid); put("p_limit", 20) }) as? JsonArray)
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { failed = true }
    }

    internal companion object {
        private fun JsonObject.int(k: String) = (this[k] as? JsonPrimitive)?.intOrNull ?: 0
        private fun JsonObject.long(k: String) = (this[k] as? JsonPrimitive)?.longOrNull ?: 0L
        fun watches(a: JsonArray?): List<WatchEntry> = a.orEmpty().mapNotNull { (it as? JsonObject)?.let { x ->
            val kind = ContentCategory.entries.firstOrNull { c -> c.name == x.str("category") } ?: ContentCategory.ANIME
            if (kind == ContentCategory.MATURE) null
            else WatchEntry(x.long("anime_id").toInt(), x.str("title").orEmpty(), x.str("cover").orEmpty(), kind, x.str("source_id").orEmpty(), x.int("episode"), x.long("pos_ms"), x.long("dur_ms"), x.long("at_ms"), x.str("source_key").orEmpty())
        } }
        fun reads(a: JsonArray?): List<KomikHistItem> = a.orEmpty().mapNotNull { (it as? JsonObject)?.let { x ->
            KomikHistItem(x.str("source").orEmpty(), x.str("comic_id").orEmpty(), x.str("title").orEmpty(), x.str("cover").orEmpty(), x.str("chapter").orEmpty(), x.int("page"), x.str("read_at").orEmpty())
        } }
        fun likes(o: JsonObject?): List<Liked> {
            if (o == null || !o.bool("ok")) throw IllegalStateException("aktivitas tidak terbaca")
            return (o["liked_list"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let { x -> Liked(x.int("anime_id"), x.str("title").orEmpty(), x.str("cover").orEmpty(), x.int("eps")) } }
        }
        fun comments(a: JsonArray?): List<Said> = a.orEmpty().mapNotNull { (it as? JsonObject)?.let { x -> Said(x.str("body").orEmpty(), x.str("created_at").orEmpty().take(10), x.int("episode")) } }
    }
}
