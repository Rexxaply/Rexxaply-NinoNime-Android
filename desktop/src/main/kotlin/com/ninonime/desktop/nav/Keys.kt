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
import com.ninonime.desktop.platform.WindowControl
import com.ninonime.desktop.player.Player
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

/** Hanya selama menonton. */
val PLAYER_SHORTCUTS = listOf(
    Shortcut(listOf("Spasi"), "Putar atau jeda"), Shortcut(listOf("F"), "Layar penuh"),
    Shortcut(listOf("←", "→"), "Mundur atau maju 5 detik"), Shortcut(listOf("↑", "↓"), "Volume"),
    Shortcut(listOf("N"), "Episode berikutnya"), Shortcut(listOf("S"), "Lewati intro"),
    Shortcut(listOf("C"), "Subtitle"), Shortcut(listOf("M"), "Matikan suara"),
)

fun Navigator.handleKey(e: KeyEvent): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    if (e.key == Key.Tab) InputKind.keyboard = true
    if (Updates.shown) { if (e.key == Key.Escape) Updates.postpone(); return e.key == Key.Escape }
    if (Player.open) return playerKey(e)
    if (e.key == Key.F1 || e.isCtrlPressed && e.key == Key.Slash) { help = !help; return true }
    if (e.key == Key.F11) { WindowControl.full = !WindowControl.full; return true }
    if (help) { if (e.key == Key.Escape) help = false; return e.key == Key.Escape }
    if (e.isCtrlPressed) {
        val n = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five).indexOf(e.key)
        return when { e.key == Key.K -> { search(); true }; n >= 0 -> { open(Tab.entries[n]); true }; else -> false }
    }
    return if (e.key == Key.Escape || e.isAltPressed && e.key == Key.DirectionLeft) back() else false
}

private val PLAYER_KEYS = mapOf(
    Key.Spacebar to "SPACE", Key.DirectionLeft to "LEFT", Key.DirectionRight to "RIGHT", Key.DirectionUp to "UP", Key.DirectionDown to "DOWN",
    Key.K to "k", Key.J to "j", Key.L to "l", Key.M to "m", Key.N to "n", Key.C to "c", Key.S to "s", Key.MediaPlayPause to "PLAYPAUSE", Key.MediaNext to "NEXT",
)

/** Selama menonton: layar penuh dan keluar diurus di sini supaya tetap jalan walau videonya belum siap, sisanya diteruskan ke pemutar. */
private fun playerKey(e: KeyEvent): Boolean {
    when {
        e.key == Key.F || e.key == Key.F11 -> Player.toggleFull()
        e.key == Key.Escape || e.isAltPressed && e.key == Key.DirectionLeft -> Player.back()
        else -> Player.key(PLAYER_KEYS[e.key]?.takeIf { !e.isCtrlPressed && !e.isAltPressed } ?: return false)
    }
    return true
}
