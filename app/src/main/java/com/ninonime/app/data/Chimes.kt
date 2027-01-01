package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue

/** Suara buatan sendiri. [file] = nama berkasnya di `res/raw` (.wav); null = tanpa suara. [id] disimpan, jangan diganti. */
enum class Chime(val id: String, val label: String, val file: String?) {
    OFF("mati", "Tanpa suara", null), BELL("lonceng", "Lonceng kuil", "nada_lonceng"), GONG("genta", "Genta panjang", "nada_genta"), BOX("kotak", "Kotak musik", "nada_kotak_musik"),
    SPARK("kilau", "Kilau", "nada_kilau"), DROP("tetes", "Tetes air", "nada_tetes"), WOOD("kayu", "Ketukan kayu", "nada_kayu"),
}

/** Kejadian yang bisa berbunyi. Bawaannya semua tanpa suara. */
enum class ChimeEvent(val key: String, val label: String) {
    COIN("nada_koin", "Dapat koin"), LEVEL("nada_level", "Naik level"), DONE("nada_tamat", "Anime tamat"), CHAT("nada_chat", "Pesan baru di chat"),
}

/** Pilihan suara di perangkat ini. Yang membunyikannya [player], dipasang masing-masing oleh HP dan PC. */
object Chimes {
    private val picks = mutableStateMapOf<ChimeEvent, Chime>()
    @Volatile var player: (Chime) -> Unit = {}
    private const val VOLUME = "nada_volume"
    /** Volume suara aplikasi, 0 sampai 100; di atasnya masih berlaku volume perangkatnya. */
    var volume by mutableIntStateOf(100); private set
    /** Pengali untuk pemutarnya. Dikuadratkan supaya geserannya terdengar merata di telinga. */
    val gain: Float get() = (volume / 100f).let { it * it }
    /** Sedang ada suara yang tidak boleh diganggu, misalnya video yang diputar. */
    @Volatile var busy: () -> Boolean = { false }

    fun of(e: ChimeEvent): Chime = picks[e] ?: (Supa.prefs().getString(e.key, null)?.let { id -> Chime.entries.firstOrNull { it.id == id } } ?: Chime.OFF)
    /** Dibaca sekali saat aplikasi dibuka, supaya [of] tidak menyentuh penyimpanan di tengah penggambaran. */
    fun load() { volume = Supa.prefs().getInt(VOLUME, 100).coerceIn(0, 100); for (e in ChimeEvent.entries) picks[e] = of(e) }
    fun choose(e: ChimeEvent, c: Chime) { picks[e] = c; Supa.prefs().edit().putString(e.key, c.id).apply(); play(c) }
    fun slide(v: Int) { volume = v.coerceIn(0, 100) }
    /** Geserannya dilepas: disimpan, lalu dibunyikan sebagai contoh dengan suara yang sedang dipakai. */
    fun settle() { Supa.prefs().edit().putInt(VOLUME, volume).apply(); play(ChimeEvent.entries.map(::of).firstOrNull { it != Chime.OFF } ?: Chime.BELL) }
    fun play(c: Chime) { if (c.file != null && volume > 0) runCatching { player(c) } }
    fun ring(e: ChimeEvent) { if (!busy()) play(of(e)) }
}
