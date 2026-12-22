package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.komik.KomikConfig
import com.ninonime.app.data.komik.KomikGate
import com.ninonime.app.ui.player.PlayerHost

/**
 * Mode aplikasi: Tonton (NinoNime) atau Baca (Ninokuu). Pilihan disimpan per akun di HP.
 * Bila gerbang [KomikConfig] tertutup (build main, RELEASED=false) mode efektif SELALU Tonton, tanpa splash.
 */
object AppMode {
    private fun key() = "app_mode_" + (Supa.session?.userId ?: "")
    private var wantRead by mutableStateOf(false)
    private var loadedFor: String? = null

    /** Memuat pilihan tersimpan untuk akun yang sedang masuk (dipanggil dari App()). */
    fun load() {
        val uid = Supa.session?.userId
        if (loadedFor == uid) return
        loadedFor = uid
        wantRead = uid != null && Supa.prefs().getString(key(), "watch") == "read"
    }

    val read: Boolean get() = KomikGate.readActive(wantRead, KomikConfig.open)

    /** Splash peralihan: null = tidak tampil; selain itu tujuan peralihan (true = ke Baca). */
    var switchingTo by mutableStateOf<Boolean?>(null); private set
    /** Dialog "Segera hadir" (gerbang tertutup). */
    var soon by mutableStateOf(false)

    /** Ketuk tombol Beralih. Gerbang tertutup → hanya dialog "Segera hadir". */
    fun requestSwitch() {
        if (!KomikConfig.open) { soon = true; return }
        if (switchingTo != null) return
        switchingTo = !read
        PlayerHost.close()          // hentikan pemutar yang masih aktif sebelum pindah mode
    }

    /** Dipanggil splash di titik tengah: mode berganti selagi layar tertutup splash. */
    fun commit() {
        val to = switchingTo ?: return
        wantRead = to
        Supa.prefs().edit().putString(key(), if (to) "read" else "watch").apply()
    }

    fun finish() { switchingTo = null }

    /** Menyamakan mode ke Baca tanpa splash (layar komik sudah terbuka, tapi pilihan tersimpan tertinggal). */
    fun ensureRead() {
        if (!KomikConfig.open || wantRead) return
        wantRead = true
        Supa.prefs().edit().putString(key(), "read").apply()
    }
}
