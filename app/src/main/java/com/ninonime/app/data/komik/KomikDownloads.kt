package com.ninonime.app.data.komik

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf
import kotlinx.coroutines.delay

/** Satu seri yang sedang/akan diunduh: [chapters] = label chapter ("357", "356", …). */
class DlJob(val src: String, val id: String, val title: String, val cover: String, val chapters: List<String>, val format: String) {
    var index by mutableIntStateOf(0)
    var page by mutableIntStateOf(0)
    var pageTotal by mutableIntStateOf(12)
    var paused by mutableStateOf(false)
    val percent: Float get() = ((index + page.toFloat() / pageTotal) / chapters.size.coerceAtLeast(1)).coerceIn(0f, 1f)
    val range: String get() = chapters.firstOrNull().orEmpty().let { a -> val b = chapters.lastOrNull().orEmpty(); if (a == b) a else "$b-$a" }
}

/** Berkas unduhan yang tersimpan di HP. */
class DlSaved(val src: String, val id: String, val title: String, val cover: String, val range: String, val count: Int, val format: String, val mb: Float, val chapterSet: Set<String>)

/**
 * Keadaan unduhan komik (hanya keadaan UI). PENTING: di Tahap 1b belum ada unduhan sungguhan; [simulate] hanya menggerakkan
 * antarmuka di build dev supaya animasinya bisa dinilai. Logika unduhan nyata (gambar → CBZ/ZIP/folder) disambungkan di Tahap 2.
 */
object KomikDownloads {
    var active by mutableStateOf<DlJob?>(null); private set
    val pending = mutableStateListOf<DlJob>()
    val saved = mutableStateListOf<DlSaved>()
    /** Ringkasan selesai ("Selesai · 2 chapter tersimpan"); tampil di banner sampai hilang sendiri. */
    var doneNote by mutableStateOf<String?>(null); private set
    var autoDelete by mutableStateOf("never")      // never | now | 1d | 7d
    var purgeOld by mutableStateOf(false)
    private var doneCount = 0

    val savedMb: Float get() = saved.sumOf { it.mb.toDouble() }.toFloat()
    val hasActivity: Boolean get() = active != null || doneNote != null

    /** Chapter yang sudah tersimpan / sedang diunduh / mengantre untuk seri ini. */
    fun savedChapters(src: String, id: String): Set<String> = saved.filter { it.src == src && it.id == id }.flatMap { it.chapterSet }.toSet()
    fun queuedChapters(src: String, id: String): Set<String> =
        (listOfNotNull(active) + pending).filter { it.src == src && it.id == id }.flatMap { it.chapters.drop(if (it === active) it.index else 0) }.toSet()

    fun enqueue(job: DlJob) {
        doneNote = null
        if (active == null) active = job else pending += job
    }

    fun togglePause() { active?.let { it.paused = !it.paused } }
    fun cancelActive() { active = pending.removeFirstOrNull(); doneNote = null }
    fun deleteSaved(s: DlSaved) { saved.remove(s) }
    fun deleteAll() { saved.clear() }
    fun dismissDone() { doneNote = null }

    private fun finish(j: DlJob) {
        saved += DlSaved(j.src, j.id, j.title, j.cover, j.range, j.chapters.size, j.format, j.chapters.size * 4.5f, j.chapters.toSet())
        doneCount += j.chapters.size
        active = pending.removeFirstOrNull()
        if (active == null) { doneNote = "Selesai · $doneCount chapter tersimpan"; doneCount = 0 }
    }

    /** SIMULASI kemajuan unduhan (lihat catatan di atas). Dipanggil dari satu LaunchedEffect di MainActivity. */
    suspend fun simulate() {
        while (true) {
            delay(450)
            val j = active ?: continue
            if (j.paused) continue
            j.page += 1
            if (j.page >= j.pageTotal) { j.page = 0; j.index += 1; if (j.index >= j.chapters.size) finish(j) }
        }
    }

    suspend fun autoHideDone() { while (true) { delay(1000); if (doneNote != null && active == null) { delay(4000); if (active == null) doneNote = null } } }
}
