package com.ninonime.app.data.download

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.EpCode

/** Keadaan pop-up unduhan selama aplikasi hidup (HP dan PC). Aturannya di [PopState]; tampilannya di masing-masing aplikasi. */
object DownloadPop {
    var state by mutableStateOf(PopState())
        private set
    /** Hasil unduhan terakhir, tampil sebentar setelah antreannya habis. */
    var ending by mutableStateOf<DlSnap?>(null)
        private set

    /** [last] = yang terakhir tampil, dalam keadaan akhirnya; null = dibatalkan atau dijeda. */
    fun seen(live: Set<String>, last: DlSnap? = null) {
        val before = state
        state = before.seen(live)
        if (live.isNotEmpty()) ending = null
        else if (!before.known.isNullOrEmpty() && !before.dismissed) ending = last
    }

    fun collapse() { state = state.collapse() }
    fun dismiss() { state = state.dismiss(); ending = null }
    fun endingShown() { ending = null }

    /** Permintaan membuka halaman Unduhan dari kartu atau notifikasi: true = komik, false = anime. */
    var open by mutableStateOf<Boolean?>(null)

    /** Pop-up sudah memberi tahu bahwa unduhannya dimulai; pesan singkat hanya perlu bila pop-up ini sudah ditutup pengguna. */
    val speaks: Boolean get() = !state.dismissed

    // ------------------------------------------------------------------------------------------------ dari antrean ke tampilan

    private fun Downloads.Job.live() = state != Downloads.St.ERROR
    private fun BatchDownload.Job.live() = state != BatchDownload.St.ERROR && state != BatchDownload.St.DONE

    /** Kunci semua unduhan anime yang belum selesai. */
    fun animeLive(): Set<String> =
        Downloads.jobs.toList().filter { it.live() }.mapTo(HashSet()) { "e" + it.id } + BatchDownload.jobs.toList().filter { it.live() }.map { "b" + it.id }

    /** Unduhan anime yang sedang jalan, atau yang berikutnya di antrean. */
    fun anime(): DlSnap? {
        val eps = Downloads.jobs.toList(); val batches = BatchDownload.jobs.toList()
        return eps.firstOrNull { it.state == Downloads.St.RUNNING }?.let(::snap)
            ?: batches.firstOrNull { it.state == BatchDownload.St.RUNNING }?.let(::snap)
            ?: eps.firstOrNull { it.state == Downloads.St.QUEUED }?.let(::snap)
            ?: batches.firstOrNull { it.state == BatchDownload.St.QUEUED }?.let(::snap)
    }

    fun snap(j: Downloads.Job): DlSnap {
        val run = j.state == Downloads.St.RUNNING
        return DlSnap(
            "e" + j.id, j.title, j.cover, DlText.line(EpCode.label(j.category, j.episode), j.resolution),
            if (run) DlPhase.RUNNING else DlPhase.WAITING, j.fraction, j.done, j.total, j.speed, animeId = j.animeId, episode = j.episode,
        )
    }

    fun snap(j: BatchDownload.Job): DlSnap {
        val run = j.state == BatchDownload.St.RUNNING
        val note = when {
            !run || j.speed > 0 -> ""
            j.statusText.startsWith("Mengekstrak") -> "Mengekstrak"
            j.statusText.startsWith("Mendaftarkan") || j.statusText.startsWith("Memasang") -> "Menyimpan"
            else -> ""
        }
        return DlSnap(
            "b" + j.id, j.title, j.cover, "Batch ${j.quality}",
            if (run) DlPhase.RUNNING else DlPhase.WAITING, j.fraction, j.done, j.total, j.speed, note = note,
        )
    }

    /** Bentuk akhir [s] setelah hilang dari antrean; null = dibatalkan. */
    fun ended(s: DlSnap): DlSnap? {
        val id = s.key.drop(1)
        val phase = if (s.key.startsWith("b")) when (BatchDownload.jobs.firstOrNull { it.id == id }?.state) {
            BatchDownload.St.DONE -> DlPhase.DONE
            BatchDownload.St.ERROR -> DlPhase.FAILED
            else -> null
        } else when {
            Downloads.jobs.any { it.id == id && it.state == Downloads.St.ERROR } -> DlPhase.FAILED
            Downloads.item(s.animeId, s.episode) != null -> DlPhase.DONE
            else -> null
        }
        return phase?.let { s.end(it) }
    }
}
