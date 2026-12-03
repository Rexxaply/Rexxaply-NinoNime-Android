package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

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
    }
    fun chatOr(tier: Int) = if (chat >= 0) chat else tier
    fun nameOr(tier: Int) = if (name >= 0) name else tier
    fun labelOr(tier: Int) = if (label >= 0) label else tier
}
