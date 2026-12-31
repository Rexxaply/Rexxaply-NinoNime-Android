package com.ninonime.app.data.komik

import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap

/**
 * Chapter terbaru dan genre untuk kartu dari sumber yang daftarnya tidak memuat keduanya. Diambil dari halaman info, hanya untuk kartu yang tampil
 * dan dua sekaligus. Kiryuu dan Komiku tidak ikut: daftarnya sudah lengkap, dan info Kiryuu bisa 2 MB per judul.
 */
object KomikFacts {
    class Facts(val chapter: String, val genres: List<String>)

    private const val FRESH_MS = 30 * 60_000L
    private val SOURCES = setOf("bacakomik", "westmanga")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Semaphore(2)
    private val asked = ConcurrentHashMap<String, Long>()
    private val found = mutableStateMapOf<String, Facts>()

    private fun key(c: KomikItem) = "${c.src}|${c.id}"
    fun missing(c: KomikItem) = c.src in SOURCES && (c.chapter.isEmpty() || c.genres.isEmpty())
    fun of(c: KomikItem): Facts? = found[key(c)]

    /** Dicari di belakang layar; hasilnya muncul sendiri lewat [of]. */
    fun find(c: KomikItem) {
        val k = key(c); val now = System.currentTimeMillis()
        if (now - (asked[k] ?: 0L) < FRESH_MS) return
        asked[k] = now
        scope.launch {
            try {
                val d = gate.withPermit { KomikApi.detail(c.src, c.id) }
                found[k] = Facts(d.chapters.maxByOrNull { it.ch.toDoubleOrNull() ?: -1.0 }?.ch.orEmpty(), d.tags)
            } catch (e: CancellationException) { throw e } catch (_: Exception) { asked.remove(k) /* kartunya tampil tanpa nomor chapter, dicoba lagi saat tampil berikutnya */ }
        }
    }
}
