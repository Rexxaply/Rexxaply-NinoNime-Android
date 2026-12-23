package com.ninonime.desktop.platform

import com.ninonime.desktop.images.ImageStore
import com.ninonime.desktop.images.Motion
import com.ninonime.desktop.images.SharedMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** Menghemat RAM dan prosesor selagi tidak ada yang melihat jendelanya (dikecilkan, atau tinggal ikon di dekat jam). */
object Idle {
    private const val WAIT = 10_000L
    private const val KEEP = 24L * 1024 * 1024
    private val resting = MutableStateFlow(0)
    val on get() = resting.value > 0

    /** Menunggu sampai jendelanya dilihat lagi. Dipakai animasi supaya tidak terus mengurai gambar. */
    suspend fun awake() { if (on) resting.first { it == 0 } }

    /** Dijalankan selama jendelanya tidak terlihat; dibatalkan begitu tampil lagi. */
    suspend fun rest(wait: Long = WAIT) {
        resting.update { it + 1 }
        try { delay(wait); withContext(Dispatchers.Default) { release() }; awaitCancellation() } finally { resting.update { it - 1 } }
    }

    /** Gambar yang tidak sedang dipakai dilepas (masih ada di disk), lalu memorinya dikembalikan ke Windows. */
    private fun release() { ImageStore.trim(KEEP); Motion.forget(); SharedMotion.forget(); System.gc() }
}
