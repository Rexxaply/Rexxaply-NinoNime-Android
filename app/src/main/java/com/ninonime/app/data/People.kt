package com.ninonime.app.data

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Halaman satu karakter, atau satu pengisi suara bila [voice] (AniList). Dipakai HP dan PC. */
@Stable
class PersonStore internal constructor(val voice: Boolean, val id: Int) {
    var page by mutableStateOf<PersonPage?>(null); private set
    var failed by mutableStateOf(false); private set
    /** AniList menjawab bahwa orangnya tidak ada. */
    var missing by mutableStateOf(false); private set
    /** Anime yang sedang dicari di sumber; 0 = tidak ada. */
    var opening by mutableIntStateOf(0); private set
    private var loaded = 0
    private var busy = false

    suspend fun load() { if (page == null) read(1) }
    /** Anime berikutnya; dipanggil saat daftarnya hampir habis. */
    suspend fun more() {
        // satu halaman bisa tidak menambah apa pun (isinya judul yang sama atau yang disaring)
        val had = page?.shows?.size ?: return; var n = 0
        while (n++ < 3 && page.let { it != null && it.next && it.shows.size == had } && !busy) { read(loaded + 1); if (failed) return }
    }

    private suspend fun read(n: Int) {
        if (busy) return
        busy = true; failed = false
        try {
            val root = AnimeExtras.ask(if (voice) PeopleLogic.VOICE else PeopleLogic.CHARACTER, buildJsonObject { put("id", id); put("p", n) })
            val got = withContext(Dispatchers.Default) { PeopleLogic.parse(root) }
            val old = page
            if (got == null) { if (old == null) missing = true else page = old.copy(next = false) }
            else if (old == null) page = got
            else page = old.copy(shows = PeopleLogic.merge(old.shows + got.shows), voices = (old.voices + got.voices).distinctBy { it.person.id }, next = got.next)
            loaded = n
        } catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true } finally { busy = false }
    }

    /** Anime yang diketuk: [open] untuk membukanya, [search] bila tidak ada yang judulnya persis sama, [say] untuk pesan singkat. */
    suspend fun tap(s: PersonShow, open: (Anime) -> Unit, search: (AnimeAsk) -> Unit, say: (String) -> Unit) {
        if (opening != 0) return
        if (s.show.status == "NOT_YET_RELEASED") { say("Anime ini belum tayang."); return }
        opening = s.show.id
        val a = try { AnimePlace.seen(s.show) ?: AnimePlace.of(s.show) } finally { opening = 0 }
        if (a != null) open(a) else AnimePlace.ask(s.show).let { if (it.words.isEmpty()) say("Anime ini belum tersedia di aplikasi.") else search(it) }
    }
}

object People {
    private val kept = object : LinkedHashMap<String, PersonStore>(16, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, PersonStore>) = size > 16 }

    /** Halaman yang baru dibuka tetap diingat, jadi Kembali tidak memuat ulang dan posisi gulirnya utuh. */
    fun of(voice: Boolean, id: Int): PersonStore = synchronized(kept) { kept.getOrPut("$voice-$id") { PersonStore(voice, id) } }
}
