package com.ninonime.desktop.nav

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.ninonime.desktop.boot.Fresh
import com.ninonime.desktop.komik.ReadMode
import com.ninonime.desktop.komik.ReadWindow
import com.ninonime.desktop.komik.Reader
import com.ninonime.desktop.platform.WindowControl
import com.ninonime.desktop.player.Player
import com.ninonime.desktop.social.Talk
import com.ninonime.desktop.update.Updates

/** Garis fokus hanya untuk yang memakai papan ketik: menyala setelah Tab, padam begitu tetikus ditekan. */
object InputKind {
    var keyboard by mutableStateOf(false)
    /** Ada kolom tulis yang aktif: huruf masuk ke sana, bukan jadi pintasan. Dipanggil = meninggalkan kolomnya. */
    var leave: (() -> Unit)? = null
}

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
    Shortcut(listOf("Ctrl", "B"), "Ninokuu, atau kembali ke NinoNime"),
    Shortcut(listOf("Ctrl", "J"), "Chat Publik"),
    Shortcut(listOf("Esc"), "Kembali"),
    Shortcut(listOf("Alt", "←"), "Halaman sebelumnya"),
    Shortcut(listOf("F11"), "Fullscreen"),
    Shortcut(listOf("Tab"), "Pindah pilihan"),
    Shortcut(listOf("Enter"), "Buka yang dipilih"),
    Shortcut(listOf("F1"), "Buka daftar ini"),
)

/** Hanya selama menonton. */
val PLAYER_SHORTCUTS = listOf(
    Shortcut(listOf("Spasi"), "Putar atau jeda"), Shortcut(listOf("F"), "Fullscreen"),
    Shortcut(listOf("←", "→"), "Mundur atau maju 5 detik"), Shortcut(listOf("↑", "↓"), "Volume"),
    Shortcut(listOf("N"), "Episode berikutnya"), Shortcut(listOf("S"), "Lewati intro atau ending"),
    Shortcut(listOf("W"), "Mini player"), Shortcut(listOf("C"), "Subtitle"), Shortcut(listOf("M"), "Matikan suara"),
)

/** Hanya selama membaca komik. */
val READER_SHORTCUTS = listOf(
    Shortcut(listOf("Spasi"), "Maju satu layar"), Shortcut(listOf("←", "→"), "Halaman sebelah"),
    Shortcut(listOf("N"), "Chapter berikutnya"), Shortcut(listOf("P"), "Chapter sebelumnya"),
    Shortcut(listOf("M"), "Ganti cara baca"), Shortcut(listOf("C"), "Daftar chapter"),
    Shortcut(listOf("+", "−"), "Lebar halaman"), Shortcut(listOf("F"), "Fullscreen"),
    Shortcut(listOf("W"), "Mode baca fokus"), Shortcut(listOf("G"), "Kunci mode baca fokus"),
)

fun Navigator.handleKey(e: KeyEvent): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    Fresh.touch()
    if (e.key == Key.Tab && InputKind.leave == null) InputKind.keyboard = true
    if (Updates.shown) { if (e.key == Key.Escape) Updates.postpone(); return e.key == Key.Escape }
    if (e.key == Key.Escape) InputKind.leave?.let { it(); return true }
    if (e.key == Key.Escape && Talk.photo != null) { Talk.photo = null; return true }
    if (Player.open && !Player.floating) return InputKind.leave == null && playerKey(e)
    if (Reader.open && !ReadWindow.on) return readerKey(e)
    if (e.key == Key.F1 || e.isCtrlPressed && e.key == Key.Slash) { help = !help; return true }
    if (e.key == Key.F11) { WindowControl.full = !WindowControl.full; return true }
    if (help) { if (e.key == Key.Escape) help = false; return e.key == Key.Escape }
    if (profile != null && e.key == Key.Escape) { profile = null; return true }
    if (e.key == Key.Escape && Talk.escape()) return true
    if (e.isCtrlPressed && e.key == Key.J) { profile = null; Talk.chat = !Talk.chat; return true }
    if (e.isCtrlPressed) {
        if (InputKind.leave != null && e.key !in listOf(Key.K, Key.B)) return false
        profile = null
        val n = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five).indexOf(e.key)
        return when { e.key == Key.K -> { search(); true }; e.key == Key.B -> { swap(); true }; n >= 0 -> { open(Tab.entries[n]); true }; else -> false }
    }
    return if (e.key == Key.Escape || e.isAltPressed && e.key == Key.DirectionLeft) back() else false
}

/** Papan ketik di jendela baca. */
fun readWindowKey(e: KeyEvent): Boolean { if (e.type != KeyEventType.KeyDown) return false; Fresh.touch(); return readerKey(e) }

/** Selama membaca: arah panah mengikuti arah bacanya. */
private fun readerKey(e: KeyEvent): Boolean {
    // saat daftar chapter terbuka, huruf dan angka masuk ke kolom carinya
    if (e.isCtrlPressed || Reader.chapters && e.key != Key.Escape) return false
    when (e.key) {
        Key.Escape -> Reader.back()
        Key.Spacebar -> Reader.turn(!e.isShiftPressed)
        Key.PageDown, Key.DirectionDown -> Reader.turn(true)
        Key.PageUp, Key.DirectionUp -> Reader.turn(false)
        Key.DirectionRight -> Reader.turn(!Reader.rtl || Reader.mode == ReadMode.SCROLL)
        Key.DirectionLeft -> if (e.isAltPressed) Reader.back() else Reader.turn(Reader.rtl && Reader.mode != ReadMode.SCROLL)
        Key.MoveHome -> Reader.turnTo(1)
        Key.MoveEnd -> Reader.turnTo(Reader.pages?.size ?: 1)
        Key.N -> Reader.next?.let { Reader.go(it.id, 1) }
        Key.P -> Reader.previous?.let { Reader.go(it.id, 1) }
        Key.M -> Reader.chooseMode(ReadMode.entries[(Reader.mode.ordinal + 1) % ReadMode.entries.size])
        Key.C -> Reader.chapters = !Reader.chapters
        Key.Equals, Key.NumPadAdd -> Reader.chooseWidth(Reader.width + .05f)
        Key.Minus, Key.NumPadSubtract -> Reader.chooseWidth(Reader.width - .05f)
        Key.F, Key.F11 -> Reader.toggleFull()
        Key.W -> ReadWindow.toggle()
        Key.G -> if (ReadWindow.on) ReadWindow.lock() else return false
        else -> return false
    }
    return true
}

private val PLAYER_KEYS = mapOf(
    Key.Spacebar to "SPACE", Key.DirectionLeft to "LEFT", Key.DirectionRight to "RIGHT", Key.DirectionUp to "UP", Key.DirectionDown to "DOWN",
    Key.K to "k", Key.J to "j", Key.L to "l", Key.M to "m", Key.N to "n", Key.C to "c", Key.S to "s", Key.MediaPlayPause to "PLAYPAUSE", Key.MediaNext to "NEXT",
)

/** Selama menonton: layar penuh dan keluar diurus di sini supaya tetap jalan walau videonya belum siap, sisanya diteruskan ke pemutar. */
private fun playerKey(e: KeyEvent): Boolean {
    when {
        e.key == Key.F || e.key == Key.F11 -> Player.toggleFull()
        e.key == Key.W && !e.isCtrlPressed -> Player.toggleFloat()
        e.key == Key.Escape || e.isAltPressed && e.key == Key.DirectionLeft -> Player.back()
        else -> Player.key(PLAYER_KEYS[e.key]?.takeIf { !e.isCtrlPressed && !e.isAltPressed } ?: return false)
    }
    return true
}
