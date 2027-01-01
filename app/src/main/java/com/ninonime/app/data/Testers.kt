package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Lencana tester awal: username yang sudah bergabung sebelum 1 Januari 2027 (batasnya ada di `nn_testers`, supabase/nn-paket-2.sql). Daftarnya diambil sekali sehari. */
object Testers {
    const val NOTE = "Ikut mencoba NinoNime sejak 2026."
    private var names by mutableStateOf<Set<String>>(emptySet())
    private val kept = Notes("nn_tester", 86_400_000L, 1)

    fun has(username: String?) = !username.isNullOrBlank() && username.lowercase() in names

    suspend fun load() {
        if (Supa.session == null || names.isNotEmpty()) return
        kept.get("daftar")?.firstOrNull()?.takeIf { it.isNotEmpty() }?.let { names = it.split(',').toSet(); return }
        try {
            val l = (Supa.rpc("nn_testers") as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.lowercase() }
            if (l.isNotEmpty()) { names = l.toSet(); kept.put("daftar", l.joinToString(",")) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { /* lencana saja: dicoba lagi lain kali */ }
    }
}
