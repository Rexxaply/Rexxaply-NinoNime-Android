package com.ninonime.app.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

data class DbTable(val name: String, val rows: Long, val bytes: Long)
data class DbBucket(val bucket: String, val n: Long, val bytes: Long)
data class DbClean(val kind: String, val n: Long)
data class DbInfo(val dbBytes: Long, val users: Long, val active7: Long, val tables: List<DbTable>, val storage: List<DbBucket>, val clean: List<DbClean>)

/** Tab Database di panel developer (supabase/nn-dev-ninokuu.sql). Semua fungsi server menolak non-admin. */
object DevDb {
    /** Batas paket gratis Supabase (500 MB database). */
    const val DB_LIMIT = 500L * 1024 * 1024

    /** Judul + penjelasan tiap pembersihan (harus sama dengan daftar di nn_dev_clean). */
    val CLEAN = linkedMapOf(
        "reports" to ("Laporan chapter lama" to "chapter_reports lebih dari 7 hari (server hanya memakai 24 jam terakhir)."),
        "notif" to ("Notifikasi lama" to "Notifikasi Ninokuu > 60 hari, dan notifikasi NinoNime yang sudah dibaca > 60 hari."),
        "cache" to ("Cache kedaluwarsa" to "Cache sumber & cache bot yang sudah lewat masa berlakunya."),
        "logs" to ("Log teknis lama" to "Log masuk, reservasi, percobaan keypass, aktivasi, fallback, bot 18+ (> 30 hari) dan log galat (> 14 hari)."),
        "presence" to ("Status online basi" to "Jejak online > 30 hari dan penghitung batas sinkron riwayat > 1 hari."),
        "tokens" to ("Token notifikasi mati" to "Token HP yang tidak diperbarui > 120 hari (aplikasi sudah dihapus / HP ganti)."),
    )

    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.l(k: String) = (this[k] as? JsonPrimitive)?.longOrNull ?: 0L
    private fun JsonObject.list(k: String) = (this[k] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()

    suspend fun load(): DbInfo {
        val o = Supa.rpc("nn_dev_db") as? JsonObject ?: throw ApiError("Server tidak menjawab.")
        return DbInfo(
            o.l("db_bytes"), o.l("users"), o.l("active7"),
            o.list("tables").map { DbTable(it.s("name"), it.l("rows"), it.l("bytes")) },
            o.list("storage").map { DbBucket(it.s("bucket"), it.l("n"), it.l("bytes")) },
            o.list("clean").map { DbClean(it.s("kind"), it.l("n")) },
        )
    }

    /** Hapus satu jenis data tidak penting; mengembalikan jumlah baris yang dihapus. Dicatat di admin_audit_logs. */
    suspend fun clean(kind: String): Long =
        (Supa.rpc("nn_dev_clean", buildJsonObject { put("p_kind", kind) }) as? JsonPrimitive)?.longOrNull ?: 0L
}
