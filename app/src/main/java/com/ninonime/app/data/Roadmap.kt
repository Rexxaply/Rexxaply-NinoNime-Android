package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

enum class RoadState(val id: String, val title: String) { DOING("doing", "Sedang dikerjakan"), PLAN("plan", "Berikutnya"), DONE("done", "Selesai") }

/** Satu rencana fitur. [mine] = sudah kudukung. */
data class RoadItem(val id: Long, val title: String, val note: String, val state: RoadState, val doneOn: String, val votes: Int, val mine: Boolean)

/** Peta jalan fitur dan dukungannya (`supabase/nn-paket-2.sql`). Isinya diatur developer dari aplikasi. */
object Roadmap {
    /** null = belum pernah dimuat. */
    var items by mutableStateOf<List<RoadItem>?>(null); private set
    var error by mutableStateOf<String?>(null); private set
    private val busy = HashSet<Long>()

    suspend fun load() {
        try {
            val l = Supa.rpc("nn_roadmap_list") as? JsonArray ?: throw ApiError("Peta jalannya belum bisa dimuat.")
            items = l.mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull null
                RoadItem((o["id"] as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null, o.str("title").orEmpty(), o.str("note").orEmpty(), RoadState.entries.firstOrNull { it.id == o.str("state") } ?: RoadState.PLAN, o.str("done_on").orEmpty(), (o["votes"] as? JsonPrimitive)?.intOrNull ?: 0, o.bool("mine"))
            }
            error = null
        } catch (e: CancellationException) { throw e } catch (e: Exception) { if (items == null) error = "Peta jalannya belum bisa dimuat. Cek internetmu, lalu coba lagi." }
    }

    /** Dukung atau batal. Angkanya berubah dulu di layar; kembaliannya pesan bila ternyata gagal. */
    suspend fun vote(x: RoadItem): String? {
        if (x.state == RoadState.DONE || !busy.add(x.id)) return null
        fun put(n: Int, mine: Boolean) { items = items?.map { if (it.id == x.id) it.copy(votes = n, mine = mine) else it } }
        put(x.votes + if (x.mine) -1 else 1, !x.mine)
        return try {
            val o = Supa.rpc("nn_roadmap_vote", buildJsonObject { put("p_id", x.id); put("p_on", !x.mine) }) as? JsonObject
            if (o == null || !o.bool("ok")) { put(x.votes, x.mine); o?.str("error") ?: "Belum tersimpan. Coba lagi." } else { (o["votes"] as? JsonPrimitive)?.intOrNull?.let { put(it, !x.mine) }; null }
        } catch (e: CancellationException) { put(x.votes, x.mine); throw e } catch (e: Exception) { put(x.votes, x.mine); "Belum tersimpan. Cek internetmu." } finally { busy.remove(x.id) }
    }

    /** Developer: tambah ([id] null), ubah, atau hapus ([state] null). Kembaliannya pesan bila gagal. */
    suspend fun save(id: Long?, title: String, note: String, state: RoadState?): String? = try {
        val o = Supa.rpc("nn_roadmap_save", buildJsonObject { if (id == null) put("p_id", JsonNull) else put("p_id", id); put("p_title", title); put("p_note", note); put("p_state", state?.id ?: "hapus") }) as? JsonObject
        if (o?.bool("ok") == true) { load(); null } else o?.str("error") ?: "Belum tersimpan. Coba lagi."
    } catch (e: CancellationException) { throw e } catch (e: Exception) { "Belum tersimpan. Cek internetmu." }
}
