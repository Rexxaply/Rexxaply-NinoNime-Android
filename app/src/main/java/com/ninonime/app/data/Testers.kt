package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** Lencana tester, hanya diberikan developer lewat Panel developer (`supabase/nn-tester.sql`). Daftar username pemiliknya diambil paling sering sekali sejam. */
object Testers {
    const val NOTE = "Ikut membantu mencoba NinoNime."
    private const val FRESH = 3_600_000L
    private var names by mutableStateOf<Set<String>>(emptySet())
    private val kept = Notes("nn_tester2", FRESH, 1)
    private var at = 0L

    fun has(username: String?) = !username.isNullOrBlank() && username.lowercase() in names

    suspend fun load(force: Boolean = false) {
        if (Supa.session == null || !force && System.currentTimeMillis() - at < FRESH) return
        if (!force) kept.get("daftar")?.firstOrNull()?.let { keep(it.split(',')); return }
        try {
            val l = (Supa.rpc("nn_testers") as? JsonArray ?: return).mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.lowercase() }
            keep(l); kept.put("daftar", l.joinToString(","))
        } catch (e: CancellationException) { throw e } catch (e: Exception) { /* lencana saja: dicoba lagi lain kali */ }
    }
    private fun keep(l: List<String>) { names = l.filter { it.isNotEmpty() }.toSet(); at = System.currentTimeMillis() }

    /** Satu pengguna di panel; [on] = punya lencana. */
    data class Row(val username: String, val name: String, val avatar: String, val on: Boolean)

    /** Developer: pemilik lencana di atas, lalu pengguna terbaru. */
    suspend fun list(q: String): List<Row> = (Supa.rpc("nn_tester_list", buildJsonObject { put("p_q", q.trim().removePrefix("@")) }) as? JsonArray).orEmpty().mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val u = o.str("username") ?: return@mapNotNull null
        Row(u, o.str("name") ?: u, o.str("avatar")?.takeIf { it.isNotBlank() }?.let { Supa.publicUrl("avatars", it) }.orEmpty(), o.bool("on"))
    }

    /** Developer: beri atau cabut. Gagal = [ApiError] dengan alasannya. */
    suspend fun set(username: String, on: Boolean) {
        val o = Supa.rpc("nn_tester_set", buildJsonObject { put("p_name", username); put("p_on", on) }) as? JsonObject
        if (o?.bool("ok") != true) throw ApiError(o?.str("error") ?: "Belum tersimpan. Coba lagi.")
        load(force = true)
    }
}
