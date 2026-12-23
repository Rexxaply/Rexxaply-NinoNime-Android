package com.ninonime.desktop.update

import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible

/**
 * Mengunduh pemasang rilis yang SEDANG terbit. Rilis lama dihapus begitu ada yang baru dan nama berkasnya sama, jadi info di [known]
 * bisa sudah basi saat pengguna menekan Update; karena itu infonya diambil ulang dulu, dan sekali lagi bila berkasnya tidak cocok.
 * Pemasang kecil yang tetap tidak bisa diambil diganti pemasang penuh. [changed] dipanggil bila versinya ternyata sudah berganti.
 */
suspend fun Updater.fetch(known: Release, wait: Long = 6_000, changed: (Release) -> Unit = {}, progress: (Float) -> Unit): File {
    var now = known
    suspend fun refresh(): Boolean {
        val r = try { runInterruptible { check() } } catch (e: CancellationException) { throw e } catch (e: Exception) { currentCoroutineContext().ensureActive(); null }
        if (r == null || r == now) return false
        now = r; changed(r); return true
    }
    refresh()
    return try { runInterruptible { download(now, progress) } } catch (e: CancellationException) { throw e } catch (e: IOException) {
        currentCoroutineContext().ensureActive()
        delay(wait)                                    // rilisnya mungkin sedang diganti
        if (!refresh() && !((e is Updater.Mismatch || e is Updater.Refused) && giveUpSmall(now))) throw e
        progress(0f)
        runInterruptible { download(now, progress) }
    }
}
