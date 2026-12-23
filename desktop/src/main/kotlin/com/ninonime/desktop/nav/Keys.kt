package com.ninonime.desktop.nav

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.ninonime.desktop.update.Updates

/** Garis fokus hanya untuk yang memakai papan ketik: menyala setelah Tab, padam begitu tetikus ditekan. */
object InputKind { var keyboard by mutableStateOf(false) }

/** Satu baris di daftar pintasan; [keys] ditulis seperti di papan ketik. */
class Shortcut(val keys: List<String>, val text: String)

/** Daftar yang ditampilkan di layar pintasan. Ubah bersama [handleKey]. */
val SHORTCUTS = listOf(
    Shortcut(listOf("Ctrl", "K"), "Cari judul"),
    Shortcut(listOf("Ctrl", "1"), "Beranda"),
    Shortcut(listOf("Ctrl", "2"), "Jadwal"),
    Shortcut(listOf("Ctrl", "3"), "Cari"),
    Shortcut(listOf("Ctrl", "4"), "Favorit"),
    Shortcut(listOf("Ctrl", "5"), "Akun"),
    Shortcut(listOf("Esc"), "Kembali"),
    Shortcut(listOf("Alt", "←"), "Halaman sebelumnya"),
    Shortcut(listOf("F11"), "Layar penuh"),
    Shortcut(listOf("Tab"), "Pindah pilihan"),
    Shortcut(listOf("Enter"), "Buka yang dipilih"),
    Shortcut(listOf("F1"), "Buka daftar ini"),
)

fun Navigator.handleKey(e: KeyEvent, fullscreen: () -> Unit = {}): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    if (e.key == Key.Tab) InputKind.keyboard = true
    if (Updates.shown) { if (e.key == Key.Escape) Updates.postpone(); return e.key == Key.Escape }
    if (e.key == Key.F1 || e.isCtrlPressed && e.key == Key.Slash) { help = !help; return true }
    if (e.key == Key.F11) { fullscreen(); return true }
    if (help) { if (e.key == Key.Escape) help = false; return e.key == Key.Escape }
    if (e.isCtrlPressed) {
        val n = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five).indexOf(e.key)
        return when { e.key == Key.K -> { search(); true }; n >= 0 -> { open(Tab.entries[n]); true }; else -> false }
    }
    return if (e.key == Key.Escape || e.isAltPressed && e.key == Key.DirectionLeft) back() else false
}
