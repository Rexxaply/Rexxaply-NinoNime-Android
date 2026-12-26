package com.ninonime.app.data.komik

import com.ninonime.app.data.download.DlPhase
import com.ninonime.app.data.download.DlSnap
import com.ninonime.app.data.download.DlText
import com.ninonime.app.data.download.end
import com.ninonime.app.data.download.guessTotal

/** Unduhan komik dalam bentuk yang dipakai pop-up dan notifikasi. */
object KomikPop {
    fun live(): Set<String> = (listOfNotNull(KomikDownloads.active) + KomikDownloads.pending.toList()).mapTo(HashSet()) { it.key }

    /** Komik yang sedang diunduh; null bila tidak ada atau sedang dijeda. */
    fun now(): DlSnap? = KomikDownloads.active?.takeIf { !it.paused }?.let(::snap)

    fun snap(j: DlJob): DlSnap {
        val total = guessTotal(j.bytes, j.percent)
        return DlSnap(
            j.key, j.title, j.cover,
            DlText.line("Chapter ${j.chapters.getOrNull(j.index).orEmpty()}", if (j.chapters.size > 1) "${j.index + 1} dari ${j.chapters.size}" else ""),
            DlPhase.RUNNING, j.percent, j.bytes, total, j.speed, comic = true, guess = true, src = j.src,
        )
    }

    /** Bentuk akhirnya; null = dibatalkan. */
    fun ended(s: DlSnap): DlSnap? = when (val n = KomikDownloads.doneNote) {
        null -> null
        else -> s.end(if (n.startsWith("Selesai")) DlPhase.DONE else DlPhase.FAILED).copy(guess = false)
    }
}
