package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import kotlinx.serialization.json.put

/**
 * Kostumisasi tampilan chat milik pengguna: tema bubble, nameplate, dan label rank (indeks tema Sovereign: 0..7 = rank, 8..27 = bingkai toko sov_01..20).
 * -1 = otomatis (mengikuti rank). Disimpan di HP per akun; yang terlihat hanya di tampilan sendiri sampai server membawa pilihan ini (lihat catatan di AGENTS.md).
 */
object Style {
    var chat by mutableStateOf(-1)
    var name by mutableStateOf(-1)
    var label by mutableStateOf(-1)

    private fun key(k: String) = "style:$k:" + (Supa.session?.userId ?: "-")
    fun load() {
        val p = Supa.prefs()
        chat = p.getInt(key("chat"), -1); name = p.getInt(key("name"), -1); label = p.getInt(key("label"), -1)
    }
    fun clear() { chat = -1; name = -1; label = -1 }
    fun set(kind: String, v: Int) {
        when (kind) { "chat" -> chat = v; "name" -> name = v; else -> label = v }
        Supa.prefs().edit().putInt(key(kind), v).apply()
        push()
    }

    /** Kirim pilihan ke server supaya terlihat di perangkat lain dan oleh pengguna lain. Gagal diam-diam (tetap tersimpan di HP). */
    private fun push() {
        val c = chat; val n = name; val l = label
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            runCatching { Supa.rpc("nn_style_set", kotlinx.serialization.json.buildJsonObject { put("p_chat", c); put("p_name", n); put("p_label", l) }) }
        }
    }

    /** Ambil pilihan dari server (akun yang sama di perangkat lain). Kalau server kosong tapi HP punya pilihan, kirim dari HP. */
    suspend fun sync() {
        val o = runCatching { Supa.rpc("nn_style_get") as? kotlinx.serialization.json.JsonObject }.getOrNull() ?: return
        fun v(k: String) = (o[k] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { !it.isString && it.content != "null" }?.content?.toIntOrNull()
        val sc = v("chat"); val sn = v("name"); val sl = v("label")
        if (sc == null && sn == null && sl == null) { if (chat >= 0 || name >= 0 || label >= 0) push(); return }
        val p = Supa.prefs().edit()
        chat = sc ?: -1; name = sn ?: -1; label = sl ?: -1
        p.putInt(key("chat"), chat).putInt(key("name"), name).putInt(key("label"), label).apply()
    }
    fun chatOr(tier: Int) = if (chat >= 0) chat else tier
    fun nameOr(tier: Int) = if (name >= 0) name else tier
    fun labelOr(tier: Int) = if (label >= 0) label else tier
}
