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
    private const val PLATE = "chat_enter_plate"
    var mine by mutableStateOf(EnterFx.SAKURA); private set
    /** Id nameplate yang dipakai untuk kartunya; kosong = memakai [mine]. */
    var plate by mutableStateOf(""); private set
    /** Semua nameplate yang ada, dan yang boleh dipakai akun ini. */
    var plates by mutableStateOf<List<CosmeticItem>>(emptyList()); private set
    private var owned by mutableStateOf<Set<String>>(emptySet())
    fun owns(c: CosmeticItem) = c.id in owned || Account.profile?.role == "developer"
    /** Tidak mengumumkan diri sama sekali. */
    val silent: Boolean get() = mine == EnterFx.NONE && plate.isEmpty()
    /** Yang menunggu ditampilkan; yang pertama sedang tampil. */
    val line = mutableStateListOf<Entrance>()
    private var open = false
    private var sent = 0L
    private val gate = EntranceGate()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun load() { mine = Supa.prefs().getString(KEY, null).let { if (it == null) EnterFx.SAKURA else EnterFx.of(it) }; plate = Supa.prefs().getString(PLATE, null).orEmpty().takeIf(Entrance.PLATE::matches).orEmpty() }

    fun pick(f: EnterFx) { mine = f; plate = ""; Supa.prefs().edit().putString(KEY, f.id).putString(PLATE, "").apply() }
    fun pick(c: CosmeticItem) { plate = c.id; Cosmetics.itemCache[c.id] = c; Supa.prefs().edit().putString(PLATE, c.id).apply() }

    /** Gambar nameplate [id]; null = belum dimuat, atau bukan nameplate. */
    fun plateOf(id: String): CosmeticItem? = if (id.isEmpty()) null else Cosmetics.itemCache[id]?.takeIf { it.type == Cosmetics.NAMEPLATE }
    suspend fun loadPlates() {
        try { owned = Cosmetics.ownedIds(); plates = Cosmetics.catalog().filter { it.type == Cosmetics.NAMEPLATE }; if (plate.isNotEmpty()) Cosmetics.ensureItems(listOf(plate)) }
        catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { /* daftarnya dicoba lagi saat pengaturannya dibuka lagi */ }
    }
    fun own(e: Entrance) = e.key == Supa.session?.userId

    /** Chat dibuka: kabari yang sedang di chat, paling sering sekali dalam lima menit. */
    fun enter(name: String, avatar: String) {
        load(); open = true
        val now = System.currentTimeMillis()
        if (silent || Supa.session == null || now - sent < EntranceGate.GAP_MS) return
        sent = now
        // aplikasi lama belum mengenal nameplate, jadi efek biasa selalu ikut dikirim sebagai gantinya
        val e = Entrance(Supa.session?.userId.orEmpty(), name, avatar, if (mine == EnterFx.NONE) EnterFx.STARDUST else mine, plate = plate)
        ChatPresence.enter(e)
        scope.launch { if (plate.isNotEmpty()) Cosmetics.ensureItems(listOf(plate)); if (open) line.add(e) }
    }
    fun leave() { open = false; line.clear() }
    fun shown(e: Entrance) { line.remove(e) }

    /** Dari soket (thread lain). Foto hanya dari penyimpanan NinoNime, supaya kabar palsu tidak bisa menyuruh aplikasi membuka alamat lain. */
    fun arrive(l: List<Entrance>) {
        if (l.isEmpty()) return
        scope.launch {
            if (!open) return@launch
            val home = Supa.publicUrl("avatars", "")
            l.mapNotNull { it.plate.takeIf(String::isNotEmpty) }.let { if (it.isNotEmpty()) Cosmetics.ensureItems(it) }
            for (e in l) if (e.fx != EnterFx.NONE && e.name.isNotBlank() && gate.pass(e.key, System.currentTimeMillis(), line.size)) line.add(if (e.avatar.startsWith(home) || StickerConfig.key(e.avatar) != null) e else e.copy(avatar = ""))
        }
    }
}
