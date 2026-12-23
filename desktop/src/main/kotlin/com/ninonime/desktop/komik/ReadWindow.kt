package com.ninonime.desktop.komik

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Supa
import com.ninonime.desktop.platform.WindowControl

/** Jendela khusus membaca: isinya hanya halaman komik, terpisah dari aplikasinya yang tetap bisa dipakai menonton atau menjelajah. */
object ReadWindow {
    var on by mutableStateOf(false); private set
    /** Selalu di atas aplikasi lain. */
    var pinned by mutableStateOf(false); private set
    /** Terkunci: tidak ada bilah, tidak bisa tergeser atau tertutup tanpa sengaja. Menggulir dan membalik halaman tetap jalan. */
    var locked by mutableStateOf(false); private set
    var full by mutableStateOf(false)
    /** Naik tiap jendelanya diminta ke depan. */
    var raise by mutableIntStateOf(0); private set

    fun toggle() { if (on) back() else open() }

    private fun open() {
        if (!Reader.open) return
        pinned = Supa.prefs().getBoolean("pc_read_pin", false); locked = false; full = false
        WindowControl.full = false; Reader.chapters = false; Reader.bars = true
        on = true
    }

    /** Kembali ke dalam aplikasi, di halaman yang sama. */
    fun back() { hide(); Reader.bars = true; WindowControl.show() }
    internal fun hide() { on = false; full = false; locked = false; Reader.chapters = false }

    fun pin() { pinned = !pinned; Supa.prefs().edit().putBoolean("pc_read_pin", pinned).apply() }
    fun lock() { locked = !locked; Reader.chapters = false; Reader.bars = !locked }
    fun show() { raise++ }

    /** Esc: daftar chapter, layar penuh, lalu kembali ke aplikasi. Saat terkunci diabaikan. */
    fun escape() { if (Reader.chapters) Reader.chapters = false else if (full) full = false else if (!locked) back() }
}
