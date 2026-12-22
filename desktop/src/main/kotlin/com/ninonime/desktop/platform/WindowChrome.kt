package com.ninonime.desktop.platform

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.ptr.IntByReference
import java.awt.Color
import java.awt.Window

/** Bilah judul asli Windows (Snap, geser, dan ubah ukuran tetap berfungsi), diwarnai sama dengan aplikasi. */
object WindowChrome {
    private const val DARK_MODE = 20
    private const val CAPTION_COLOR = 35      // Windows 11; di Windows 10 diabaikan dan tetap gelap
    private const val CAPTION = 0x18100B      // #0B1018 dalam urutan BGR

    private interface Dwm : Library { fun DwmSetWindowAttribute(h: HWND, attr: Int, value: IntByReference, size: Int): Int }

    fun dark(window: Window) {
        window.background = Color(0x0B1018)
        if (!isWindows) return
        runCatching {
            val dwm = Native.load("dwmapi", Dwm::class.java)
            val h = HWND(Pointer(Native.getWindowID(window)))
            dwm.DwmSetWindowAttribute(h, DARK_MODE, IntByReference(1), 4)
            dwm.DwmSetWindowAttribute(h, CAPTION_COLOR, IntByReference(CAPTION), 4)
        }
    }
}
