package com.ninonime.desktop.link

import com.ninonime.app.data.Supa
import com.ninonime.desktop.boot.Boot
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Menitipkan sidik jari dan kunci komputer ini ke akun sendiri (supabase/nn-pc-hubung.sql), sehingga HP dengan akun yang sama tersambung tanpa
 * kode. Kuncinya hanya berguna di WiFi yang sama. Bila server belum punya fungsinya, yang tersisa cara kode 6 angka.
 */
internal object LinkAccount {
    private fun prefs() = Boot.context.getSharedPreferences("hubung", 0)

    fun publish(store: LinkStore) {
        val uid = Supa.session?.userId ?: return
        Boot.scope.launch {
            val p = prefs()
            val old = p.getString("akun_kunci", null)?.takeIf { p.getString("akun", null) == uid && store.allowed(it) != null }
            val token = old ?: store.accountToken(uid).also { p.edit().putString("akun", uid).putString("akun_kunci", it).commit() }
            runCatching { Supa.rpc("nn_pc_put", buildJsonObject { put("p_id", store.id); put("p_name", Link.name); put("p_fp", store.fingerprint); put("p_token", token) }) }
        }
    }

    /** "Lepaskan" pada HP yang tersambung lewat akun: kuncinya ditarik, dan baru dititipkan lagi saat aplikasi dibuka berikutnya. */
    suspend fun withdraw(store: LinkStore) { prefs().edit().remove("akun_kunci").commit(); runCatching { Supa.rpc("nn_pc_drop", buildJsonObject { put("p_id", store.id) }) } }
}
