package com.ninonime.app.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

data class DevStats(val users: Long, val chatToday: Long, val chatTotal: Long, val commentsToday: Long, val commentsTotal: Long, val saved: Long, val hidden: Long, val restricted: Long)
data class DevTable(val name: String, val rows: Long, val bytes: Long)
data class DevStorage(val dbBytes: Long, val dbQuota: Long, val tables: List<DevTable>)
data class Announcement(val id: Long, val title: String, val body: String, val createdAt: String?, val push: Boolean, val live: Boolean, val pinnedUntil: String?, val sent: Long)
data class ModItem(val id: Long, val body: String, val createdAt: String?, val hidden: Boolean, val userId: String, val name: String, val anime: Long?, val episode: Int?, val restricted: Boolean)
data class Restricted(val userId: String, val name: String, val banned: Boolean, val mutedUntil: String?)
data class PinnedAnn(val id: Long, val title: String, val body: String, val createdAt: String?)

/** Panel developer NinoNime (supabase/nn-dev.sql). Semua fungsi ditolak server ("Khusus admin.") bila bukan admin. */
object Dev {
    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.l(k: String) = (this[k] as? JsonPrimitive)?.longOrNull ?: 0L
    private fun JsonObject.b(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull ?: false
    private fun rows(e: JsonElement?) = (e as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()

    suspend fun stats(): DevStats {
        val o = Supa.rpc("nn_dev_stats") as? JsonObject ?: JsonObject(emptyMap())
        return DevStats(o.l("users"), o.l("chat_today"), o.l("chat_total"), o.l("comments_today"), o.l("comments_total"), o.l("saved_total"), o.l("hidden"), o.l("restricted"))
    }

    suspend fun storage(): DevStorage {
        val o = Supa.rpc("nn_dev_storage") as? JsonObject ?: JsonObject(emptyMap())
        return DevStorage(o.l("db_bytes"), o.l("db_quota"), rows(o["tables"]).map { DevTable(it.s("name").orEmpty(), it.l("rows"), it.l("bytes")) })
    }

    /** Jumlah baris yang dihapus. kind: chat | comments | notifs | hidden | restrict. */
    suspend fun cleanup(kind: String, days: Int): Long =
        (Supa.rpc("nn_dev_cleanup", buildJsonObject { put("p_kind", kind); put("p_days", days) }) as? JsonObject)?.l("deleted") ?: 0L

    suspend fun announcements(): List<Announcement> = rows(Supa.rpc("nn_ann_list")).map {
        Announcement(it.l("id"), it.s("title").orEmpty(), it.s("body").orEmpty(), it.s("created_at"), it.b("push"), it.b("live"), it.s("pinned_until"), it.l("sent"))
    }

    /** Mengembalikan jumlah pengguna yang menerima notifikasi (0 bila tanpa notifikasi). */
    suspend fun post(title: String, body: String, pin: Boolean, days: Int, push: Boolean): Long =
        (Supa.rpc("nn_ann_post", buildJsonObject { put("p_title", title); put("p_body", body); put("p_pin", pin); put("p_days", days); put("p_push", push) }) as? JsonObject)?.l("sent") ?: 0L

    suspend fun pin(id: Long, on: Boolean, days: Int = 3) { Supa.rpc("nn_ann_pin", buildJsonObject { put("p_id", id); put("p_on", on); put("p_days", days) }) }
    suspend fun withdraw(id: Long) { Supa.rpc("nn_ann_delete", buildJsonObject { put("p_id", id) }) }

    /** Pengumuman tersemat untuk semua pengguna (banner di Chat publik); null bila tidak ada. */
    suspend fun pinned(): PinnedAnn? {
        val o = Supa.rpc("nn_ann_current") as? JsonObject ?: return null
        val id = o.l("id").takeIf { it > 0 } ?: return null
        return PinnedAnn(id, o.s("title").orEmpty(), o.s("body").orEmpty(), o.s("created_at"))
    }

    suspend fun recent(kind: String): List<ModItem> = rows(Supa.rpc("nn_mod_recent", buildJsonObject { put("p_kind", kind); put("p_limit", 40) })).map {
        ModItem(it.l("id"), it.s("body").orEmpty(), it.s("created_at"), it.b("hidden"), it.s("user_id").orEmpty(), it.s("name") ?: "Pengguna",
            it.l("anime_id").takeIf { a -> a > 0 }, (it["episode"] as? JsonPrimitive)?.intOrNull, it.b("restricted"))
    }

    suspend fun hide(kind: String, id: Long, hidden: Boolean) { Supa.rpc("nn_mod_hide", buildJsonObject { put("p_kind", kind); put("p_id", id); put("p_hidden", hidden) }) }
    suspend fun delete(kind: String, id: Long) { Supa.rpc(if (kind == "chat") "nn_chat_delete" else "nn_comment_delete", buildJsonObject { put("p_id", id) }) }

    /** mute: menit (0 = cabut bisu), ban: true/false/null (null = biarkan). */
    suspend fun restrict(user: String, mute: Int? = null, ban: Boolean? = null) {
        Supa.rpc("nn_mod_restrict", buildJsonObject { put("p_user", user); if (mute != null) put("p_mute_minutes", mute); if (ban != null) put("p_ban", ban) })
    }

    suspend fun restricted(): List<Restricted> = rows(Supa.rpc("nn_mod_restricted")).map { Restricted(it.s("user_id").orEmpty(), it.s("name") ?: "Pengguna", it.b("banned"), it.s("muted_until")) }

    // ---- pendukung Trakteer: bingkai premium & koin ----
    data class Grant(val who: String, val frame: String, val createdAt: String?)

    private fun msg(r: JsonElement?, ok: String): String {
        val o = r as? JsonObject
        return if (o?.b("ok") == true) ok else (o?.s("error") ?: "Gagal.")
    }
    suspend fun grantFrame(email: String, frame: String, on: Boolean): String =
        msg(Supa.rpc("nn_frame_grant", buildJsonObject { put("p_username", email.trim()); put("p_frame", frame); put("p_on", on) }), if (on) "Bingkai diberikan" else "Bingkai dicabut")
    suspend fun grantCoins(email: String, amount: Int): String =
        msg(Supa.rpc("nn_coin_grant", buildJsonObject { put("p_username", email.trim()); put("p_amount", amount) }), "Koin ditambahkan")
    /** Akses toggle 18+: cari akun lewat Kode ID Top Up (TU-XXXXXXXX), aktifkan / cabut. Mengembalikan pesan untuk ditampilkan. */
    suspend fun setMatureAccess(topupCode: String, enabled: Boolean): String {
        val o = Supa.rpc("nn_admin_set_mature_access", buildJsonObject { put("p_topup_code", topupCode.trim()); put("p_enabled", enabled) }) as? JsonObject
        if (o?.b("ok") != true) return o?.s("error") ?: "Gagal."
        return (if (enabled) "Akses 18+ diaktifkan untuk " else "Akses 18+ dicabut dari ") + (o.s("display_name") ?: o.s("username") ?: "pengguna")
    }
    suspend fun grants(): List<Grant> = rows(Supa.rpc("nn_frame_grants")).map { Grant(it.s("email") ?: it.s("username") ?: "?", it.s("frame_id").orEmpty(), it.s("created_at")) }
}
