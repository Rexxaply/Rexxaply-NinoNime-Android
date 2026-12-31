package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * Gaya nama semua orang (server: supabase/nn-gaya-nama.sql). Layar meminta lewat [ask]; permintaan yang berdekatan dikirim sekaligus dan jawabannya diingat
 * sebentar, jadi satu layar cukup satu panggilan per jenis. Semuanya dipanggil dari thread utama.
 */
object NameLooks {
    /** Gaya sendiri; null = nama biasa. */
    var mine by mutableStateOf<NameLook?>(null)
        private set
    private var min by mutableStateOf<Map<String, Int>>(emptyMap())
    private val seen = mutableStateMapOf<String, NameLook>()

    private const val FRESH = 120_000L
    private val asked = HashMap<String, Long>()
    private val wait = LinkedHashSet<Pair<String, String>>()
    private var job: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private fun key() = "name_look:" + (Supa.session?.userId ?: "-")
    private fun now() = System.nanoTime() / 1_000_000

    /** Dipanggil saat aplikasi dibuka dan sesudah masuk. */
    fun load() {
        mine = NameLook.parse(Supa.prefs().getString(key(), null))
        if (Supa.session != null) scope.launch { sync() }
    }
    fun clear() { job?.cancel(); mine = null; seen.clear(); asked.clear(); wait.clear() }

    private fun keep(l: NameLook?) { mine = l; Supa.prefs().edit().putString(key(), l?.code).apply() }

    /** Samakan dengan server: gaya yang dipasang di perangkat lain, dan level tiap efek yang mungkin sudah diubah. */
    suspend fun sync() {
        val who = Supa.session?.userId ?: return
        val o = try { Supa.rpc("nn_name_look_get").obj() ?: return } catch (e: CancellationException) { throw e } catch (_: Exception) { return }
        if (Supa.session?.userId != who) return
        o["min"].obj()?.let { m -> min = m.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.intOrNull?.let { k to it } }.toMap() }
        keep(NameLook.parse(o.str("look")))
    }

    /** Level untuk membuka [fx]. */
    fun need(fx: NameFx) = min[fx.id] ?: fx.min

    /** Pasang gaya untuk semua orang; null = kembali ke nama biasa. Hasilnya null bila berhasil, atau pesan galatnya. */
    suspend fun wear(l: NameLook?): String? = try {
        val o = Supa.rpc("nn_name_look_set", buildJsonObject { if (l == null) put("p_look", JsonNull) else put("p_look", l.code) }).obj()
        if (o?.bool("ok") == true) { keep(l); null } else o?.str("error") ?: "Gaya nama belum tersimpan. Coba lagi."
    } catch (e: CancellationException) { throw e } catch (e: Exception) { e.message ?: "Gaya nama belum tersimpan. Coba lagi." }

    /** Gaya yang sudah diketahui. [kind]: "user" (id akun), "name" (username), "comment", atau "komik" (nomor komentar). */
    fun of(kind: String, id: String): NameLook? = seen["$kind:${id.lowercase()}"]

    internal fun learn(kind: String, looks: Map<String, NameLook?>) = looks.forEach { (id, l) -> val k = "$kind:$id"; if (l == null) seen.remove(k) else if (seen[k] != l) seen[k] = l }

    fun ask(kind: String, id: String) {
        if (id.isBlank() || Supa.session == null) return
        val k = "$kind:${id.lowercase()}"; val t = now()
        if (t < (asked[k] ?: Long.MIN_VALUE)) return
        if (asked.size > 3_000) { asked.clear(); seen.clear() }
        asked[k] = t + FRESH; wait += kind to id.lowercase()
        if (job?.isActive != true) job = scope.launch { delay(120); send() }
    }

    private suspend fun send() {
        var again = 0
        while (wait.isNotEmpty()) {
            val all = wait.toList(); wait.clear()
            for ((kind, ids) in all.groupBy({ it.first }, { it.second })) for (part in ids.chunked(100)) {
                try {
                    val o = Supa.rpc("nn_name_looks", buildJsonObject { put("p_kind", kind); putJsonArray("p_ids") { part.forEach { add(it) } } }).obj() ?: continue
                    learn(kind, part.associateWith { NameLook.parse(o.str(it)) })
                } catch (e: CancellationException) { throw e } catch (_: Exception) { part.forEach { wait += kind to it } }
            }
            // internet putus: dicoba beberapa kali lagi, sesudah itu menunggu layar memintanya
            if (wait.isNotEmpty() && ++again > 3) { wait.forEach { asked.remove("${it.first}:${it.second}") }; wait.clear() } else if (wait.isNotEmpty()) delay(6_000L * again) else delay(120)
        }
    }
}
