package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Efek masuk Chat Publik: pilihan sendiri (disamakan dengan akun lewat `SettingsSync`), dan antrean orang yang baru masuk. Dikirim lewat [ChatPresence], tanpa tabel di server. */
object Enters {
    private const val KEY = "chat_enter"
    var mine by mutableStateOf(EnterFx.SAKURA); private set
    /** Yang menunggu ditampilkan; yang pertama sedang tampil. */
    val line = mutableStateListOf<Entrance>()
    private var open = false
    private var sent = 0L
    private val gate = EntranceGate()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun load() { mine = Supa.prefs().getString(KEY, null).let { if (it == null) EnterFx.SAKURA else EnterFx.of(it) } }

    fun pick(f: EnterFx) { mine = f; Supa.prefs().edit().putString(KEY, f.id).apply() }
    fun own(e: Entrance) = e.key == Supa.session?.userId

    /** Chat dibuka: kabari yang sedang di chat, paling sering sekali dalam lima menit. */
    fun enter(name: String, avatar: String) {
        load(); open = true
        val now = System.currentTimeMillis()
        if (mine == EnterFx.NONE || Supa.session == null || now - sent < EntranceGate.GAP_MS) return
        sent = now
        val e = Entrance(Supa.session?.userId.orEmpty(), name, avatar, mine)
        line.add(e); ChatPresence.enter(e)
    }
    fun leave() { open = false; line.clear() }
    fun shown(e: Entrance) { line.remove(e) }

    /** Dari soket (thread lain). Foto hanya dari penyimpanan NinoNime, supaya kabar palsu tidak bisa menyuruh aplikasi membuka alamat lain. */
    fun arrive(l: List<Entrance>) {
        if (l.isEmpty()) return
        scope.launch {
            if (!open) return@launch
            val home = Supa.publicUrl("avatars", "")
            for (e in l) if (e.fx != EnterFx.NONE && e.name.isNotBlank() && gate.pass(e.key, System.currentTimeMillis(), line.size)) line.add(if (e.avatar.startsWith(home) || StickerConfig.key(e.avatar) != null) e else e.copy(avatar = ""))
        }
    }
}
