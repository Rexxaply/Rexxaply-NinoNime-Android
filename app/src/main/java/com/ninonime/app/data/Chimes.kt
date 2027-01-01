package com.ninonime.app.data

import androidx.compose.runtime.mutableStateMapOf

/** Suara buatan sendiri. [file] = nama berkasnya di `res/raw` (.wav); null = tanpa suara. [id] disimpan, jangan diganti. */
enum class Chime(val id: String, val label: String, val file: String?) {
    OFF("mati", "Tanpa suara", null), BELL("lonceng", "Lonceng kuil", "nada_lonceng"), GONG("genta", "Genta panjang", "nada_genta"), BOX("kotak", "Kotak musik", "nada_kotak_musik"),
    SPARK("kilau", "Kilau", "nada_kilau"), DROP("tetes", "Tetes air", "nada_tetes"), WOOD("kayu", "Ketukan kayu", "nada_kayu"),
}

/** Kejadian yang bisa berbunyi, dengan suara bawaannya. */
enum class ChimeEvent(val key: String, val label: String, val own: Chime) {
    COIN("nada_koin", "Dapat koin", Chime.BELL), LEVEL("nada_level", "Naik level", Chime.GONG), DONE("nada_tamat", "Anime tamat", Chime.BOX), CHAT("nada_chat", "Pesan baru di chat", Chime.OFF),
}

/** Pilihan suara di perangkat ini. Yang membunyikannya [player], dipasang masing-masing oleh HP dan PC. */
object Chimes {
    private val picks = mutableStateMapOf<ChimeEvent, Chime>()
    @Volatile var player: (Chime) -> Unit = {}
    /** Sedang ada suara yang tidak boleh diganggu, misalnya video yang diputar. */
    @Volatile var busy: () -> Boolean = { false }

    fun of(e: ChimeEvent): Chime = picks[e] ?: (Supa.prefs().getString(e.key, null)?.let { id -> Chime.entries.firstOrNull { it.id == id } } ?: e.own)
    /** Dibaca sekali saat aplikasi dibuka, supaya [of] tidak menyentuh penyimpanan di tengah penggambaran. */
    fun load() { for (e in ChimeEvent.entries) picks[e] = of(e) }
    fun choose(e: ChimeEvent, c: Chime) { picks[e] = c; Supa.prefs().edit().putString(e.key, c.id).apply(); play(c) }
    fun play(c: Chime) { if (c.file != null) runCatching { player(c) } }
    fun ring(e: ChimeEvent) { if (!busy()) play(of(e)) }
}
