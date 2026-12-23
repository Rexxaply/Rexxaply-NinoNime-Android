package com.ninonime.desktop.boot

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.SettingsSync
import com.ninonime.app.data.Social
import com.ninonime.app.data.Supa
import com.ninonime.app.data.WatchSync
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.komik.KomikReader
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Menyamakan PC dengan perangkat lain di akun yang sama. Diambil saat jendelanya kembali dipakai (fokus, atau disentuh lagi setelah lama diam),
 * dikirim saat ditinggalkan dan sebelum aplikasi ditutup. Tidak ada yang diperiksa ke server selama PC-nya dibiarkan.
 */
object Fresh {
    private const val IDLE_MS = 45_000L
    private const val GAP_MS = 15_000L
    /** Naik tiap kali data dari perangkat lain mungkin berubah; layar komik memuat ulang dirinya. */
    var tick by mutableIntStateOf(0); private set
    private var touched = System.currentTimeMillis()
    private var pulled = 0L

    /** Dipanggil tiap tetikus atau papan ketik dipakai. */
    fun touch() { val now = System.currentTimeMillis(); val idle = now - touched; touched = now; if (idle > IDLE_MS) pull() }

    fun pull() {
        val now = System.currentTimeMillis()
        if (Supa.session == null || now - pulled < GAP_MS) return
        pulled = now
        WatchSync.onForeground(); SettingsSync.onForeground(); KomikLibrary.expire(); tick++
        Boot.scope.launch { Social.refreshUnread() }
    }

    fun push() { WatchSync.flushNow(); KomikReader.flush(); SettingsSync.flushNow() }

    /** Sebelum aplikasi ditutup: ditunggu sebentar, dan yang belum terkirim menyusul saat dibuka lagi. */
    suspend fun finish() { withTimeoutOrNull(2_500) { coroutineScope { launch { WatchSync.flushWait() }; launch { KomikReader.flushWait() }; launch { SettingsSync.flush() } } } }
}
