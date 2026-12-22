package com.ninonime.app.data

import com.ninonime.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

data class BrokenReport(
    val id: Long, val source: String, val title: String, val category: String, val episode: Int,
    val server: String, val reason: String, val users: Long, val last: String, val ver: String,
)

/**
 * Laporan "video rusak" dari pemutar (supabase/nn-player-report.sql). Satu panggilan kecil per laporan; laporan yang sama digabung
 * di server dan dibatasi per akun per hari. Judul 18+ tidak pernah dikirim (lihat ReportLogic.canReport).
 */
object PlayerReport {
    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.l(k: String) = (this[k] as? JsonPrimitive)?.longOrNull ?: 0L

    /** Mengembalikan pesan untuk pengguna; tidak melempar. */
    suspend fun send(a: Anime, episode: Int, server: String, reason: String): String {
        if (a.category == ContentCategory.MATURE) return "Laporan tidak tersedia untuk judul ini."
        return try {
            val r = Supa.rpc("nn_report_player", buildJsonObject {
                put("p_anime", a.id); put("p_source", a.sourceId); put("p_title", a.title); put("p_cat", a.category.name)
                put("p_ep", episode); put("p_server", server); put("p_reason", reason); put("p_ver", BuildConfig.VERSION_NAME)
            })
            when ((r as? JsonPrimitive)?.contentOrNull) {
                "ok" -> "Laporan terkirim. Terima kasih."
                "sudah" -> "Kamu sudah melaporkan ini."
                "batas" -> "Batas laporan hari ini sudah tercapai."
                else -> "Laporan belum bisa dikirim."
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "Laporan belum bisa dikirim. Coba lagi nanti."
        }
    }

    /** Daftar laporan untuk panel developer (server menolak non-admin). */
    suspend fun list(): List<BrokenReport> = (Supa.rpc("nn_dev_reports") as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty().map {
        BrokenReport(it.l("id"), it.s("source"), it.s("title"), it.s("category"), it.l("episode").toInt(), it.s("server"), it.s("reason"), it.l("users"), it.s("last"), it.s("ver"))
    }

    suspend fun done(id: Long) { Supa.rpc("nn_dev_report_done", buildJsonObject { put("p_id", id) }) }
}
