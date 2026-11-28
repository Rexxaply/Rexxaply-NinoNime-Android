package com.ninonime.app.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** Satu baris daftar keypass (nn_keypass_list2). Sama dengan js/admin.js versi web. */
data class KeypassRow(
    val code: String, val note: String?, val createdAt: String?, val redeemedAt: String?, val revoked: Boolean,
    val email: String?, val reservedEmail: String?, val wa: String?, val expiresAt: String?, val releasedAt: String?,
) {
    val inUse get() = redeemedAt != null && !revoked
    /** Status: (jenis, label). Jenis: off / on / exp / new — urutan pemeriksaan sama dengan versi web. */
    val status: Pair<String, String>
        get() = when {
            releasedAt != null -> "off" to "Dilepas pemiliknya"
            revoked -> "off" to "Dicabut"
            redeemedAt != null -> "on" to "Dipakai"
            expiresAt != null && (runCatching { OffsetDateTime.parse(expiresAt).toInstant().toEpochMilli() }.getOrNull() ?: Long.MAX_VALUE) < System.currentTimeMillis() -> "exp" to "Kedaluwarsa"
            else -> "new" to "Belum dipakai"
        }
}

data class BotKeyRow(val id: Long, val label: String?, val createdAt: String?, val lastUsedAt: String?, val revoked: Boolean)

/** Panel developer: keypass & kunci bot WhatsApp. Semua fungsi ditolak server ("Khusus admin.") bila bukan admin. */
object Admin {
    private val BULAN = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")

    /** "12 Mar 2026" dalam WIB (sama dengan fmtDate versi web). */
    fun fmtDate(iso: String?): String {
        if (iso.isNullOrEmpty()) return ""
        val t = runCatching { OffsetDateTime.parse(iso) }.getOrNull() ?: return ""
        val d = t.withOffsetSameInstant(ZoneOffset.ofHours(7))
        return "%02d %s %d".format(d.dayOfMonth, BULAN[d.monthValue - 1], d.year)
    }

    private fun JsonObject.s(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
    private fun JsonElement?.rows(): List<JsonObject> = (this as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()

    suspend fun keypasses(): List<KeypassRow> {
        val args = buildJsonObject { put("p_limit", 200) }
        val raw = try { Supa.rpc("nn_keypass_list2", args) } catch (e: ApiError) { Supa.rpc("nn_keypass_list", args) }
        return raw.rows().map {
            KeypassRow(
                code = it.s("code").orEmpty(), note = it.s("note"), createdAt = it.s("created_at"), redeemedAt = it.s("redeemed_at"),
                revoked = it.bool("revoked"), email = it.s("email"), reservedEmail = it.s("reserved_email"), wa = it.s("wa"),
                expiresAt = it.s("expires_at"), releasedAt = it.s("released_at"),
            )
        }
    }

    /** Buat [count] keypass sekaligus (1–50). Mengembalikan kodenya. */
    suspend fun makeKeypass(count: Int, note: String): List<String> {
        val raw = Supa.rpc("nn_make_keypass", buildJsonObject { put("p_count", count.coerceIn(1, 50)); put("p_note", note.trim()) })
        return (raw as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()
    }

    suspend fun revoke(code: String, revoked: Boolean) {
        Supa.rpc("nn_revoke_keypass", buildJsonObject { put("p_code", code); put("p_revoked", revoked) })
    }

    suspend fun delete(code: String) {
        val r = Supa.rpc("nn_delete_keypass", buildJsonObject { put("p_code", code) }).obj()
        if (r != null && r["ok"] != null && !r.bool("ok")) throw ApiError(r.str("error") ?: "Gagal menghapus keypass.")
    }

    /** Hapus semua keypass yang belum pernah dipakai. Mengembalikan jumlahnya. */
    suspend fun deleteUnused(): Int = (Supa.rpc("nn_delete_unused_keypass").obj()?.get("deleted") as? JsonPrimitive)?.intOrNull ?: 0

    suspend fun botKeys(): List<BotKeyRow> = Supa.rpc("nn_list_bot_keys").rows().map {
        BotKeyRow(
            id = (it["id"] as? JsonPrimitive)?.longOrNull ?: 0, label = it.s("label"), createdAt = it.s("created_at"),
            lastUsedAt = it.s("last_used_at"), revoked = it.bool("revoked"),
        )
    }

    /** Buat kunci bot baru. Kunci hanya bisa dilihat sekali. */
    suspend fun makeBotKey(label: String): String =
        (Supa.rpc("nn_make_bot_key", buildJsonObject { put("p_label", label.trim()) }) as? JsonPrimitive)?.contentOrNull
            ?: throw ApiError("Gagal membuat kunci bot.")

    suspend fun revokeBotKey(id: Long) { Supa.rpc("nn_revoke_bot_key", buildJsonObject { put("p_id", id) }) }
}
