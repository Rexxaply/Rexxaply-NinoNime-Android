package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Judul yang baru ditamatkan. */
class Finish(val anime: Anime, val line: String)

/** Perayaan sekali per judul saat episode terakhirnya selesai ditonton. Dipakai HP dan PC; catatannya disimpan per akun di perangkat ini. */
object FinishParty {
    var now by mutableStateOf<Finish?>(null)
        private set

    private fun key(k: String) = "${k}_${Supa.session?.userId ?: "anon"}"
    private fun today() = java.time.LocalDate.now().toEpochDay()

    /** Judul [id] baru mulai ditonton dari episode pertamanya. */
    fun begin(id: Int) {
        val p = Supa.prefs(); val k = key("tamat_mulai")
        p.edit().putString(k, FinishRules.note(p.getString(k, "").orEmpty(), id, today())).apply()
    }

    /** Episode [episode] selesai. [codes] = semua episodenya, berurutan. */
    fun check(a: Anime, episode: Int, codes: List<Int>) {
        if (a.category == ContentCategory.MATURE || codes.isEmpty()) return
        val full = AnimeCache.get(a.id) ?: a
        val seen = codes.count { it == episode || WatchHistory.watched(a.id, it) }
        if (!FinishRules.due(FinishRules.ended(full.airing, full.status), episode, codes, seen)) return
        val p = Supa.prefs(); val k = key("tamat_sudah"); val raw = p.getString(k, "").orEmpty()
        if (FinishRules.read(raw, a.id) != null) return
        p.edit().putString(k, FinishRules.note(raw, a.id, today(), 600)).apply()
        now = Finish(full, FinishRules.line(codes.size, FinishRules.days(FinishRules.read(p.getString(key("tamat_mulai"), "").orEmpty(), a.id), today())))
        Chimes.ring(ChimeEvent.DONE)
    }

    fun close() { now = null }
}
