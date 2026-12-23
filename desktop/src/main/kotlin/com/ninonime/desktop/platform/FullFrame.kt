package com.ninonime.desktop.platform

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.win32.StdCallLibrary
import java.awt.Window

/**
 * Layar penuh cara peramban: bingkai Windows dilepas lalu jendelanya dibuat persis seukuran monitor, dan saat keluar letak serta keadaannya
 * (biasa atau dimaksimalkan) dikembalikan oleh Windows sendiri. Mode layar penuh bawaan Java tidak dipakai: dari jendela yang dimaksimalkan,
 * bingkai tak terlihat selebar 8 px dan sudut bulatnya tertinggal, dan sepulangnya keadaan maksimal hilang.
 */
class FullFrame(private val window: Window, private val rounded: Boolean = false) {
    private var place: Memory? = null
    private var style = 0

    val on get() = place != null
    /** Keadaan sebelum layar penuh. */
    val maximized get() = place?.getInt(8) == SW_MAXIMIZED

    /** false = tidak bisa di sini (bukan Windows, atau Windows menolak): pakai cara lain. */
    fun set(full: Boolean): Boolean = isWindows && runCatching { if (full) enter() else leave() }.onFailure { Crash.note("layar penuh", it) }.getOrDefault(false)

    private fun enter(): Boolean {
        if (on) return true
        val h = handle()
        val now = Memory(44).apply { clear(); setInt(0, 44) }           // WINDOWPLACEMENT: ukuran, tanda, keadaan, titik kecil, titik maksimal, letak biasa
        val info = Memory(40).apply { clear(); setInt(0, 40) }          // MONITORINFO: ukuran, luas monitor, luas kerja, tanda
        if (!user.GetWindowPlacement(h, now) || !user.GetMonitorInfoW(user.MonitorFromWindow(h, 2) ?: return false, info)) return false
        val (l, t, r, b) = info.getIntArray(4, 4).toList()
        style = user.GetWindowLongW(h, GWL_STYLE); place = now
        user.SetWindowLongW(h, GWL_STYLE, style and FRAME.inv())
        WindowChrome.corner(window, SQUARE)
        user.SetWindowPos(h, null, l, t, r - l, b - t, SWP_FRAMECHANGED or SWP_NOOWNERZORDER)
        settle(h); return true
    }

    private fun leave(): Boolean {
        val old = place ?: return false
        val h = handle()
        // tanda "maksimal" sengaja belum dikembalikan: Windows yang memaksimalkannya lagi, supaya ukurannya dihitung ulang
        user.SetWindowLongW(h, GWL_STYLE, style and WS_MAXIMIZE.inv())
        WindowChrome.corner(window, if (rounded) ROUND else 0)
        user.SetWindowPlacement(h, old); place = null
        settle(h); return true
    }

    /** Bingkainya dihitung sekali lagi di ukuran akhirnya, lalu isi jendela mengikuti. */
    private fun settle(h: Pointer) { user.SetWindowPos(h, null, 0, 0, 0, 0, SWP_REFRAME); window.invalidate(); window.validate() }
    private fun handle() = Pointer(Native.getWindowID(window))

    @Suppress("FunctionName")
    private interface User : StdCallLibrary {
        fun GetWindowPlacement(h: Pointer, place: Pointer): Boolean
        fun SetWindowPlacement(h: Pointer, place: Pointer): Boolean
        fun GetWindowLongW(h: Pointer, index: Int): Int
        fun SetWindowLongW(h: Pointer, index: Int, value: Int): Int
        fun SetWindowPos(h: Pointer, after: Pointer?, x: Int, y: Int, w: Int, hh: Int, flags: Int): Boolean
        fun MonitorFromWindow(h: Pointer, flags: Int): Pointer?
        fun GetMonitorInfoW(monitor: Pointer, info: Pointer): Boolean
    }

    private companion object {
        const val GWL_STYLE = -16
        const val SW_MAXIMIZED = 3
        const val WS_MAXIMIZE = 0x1000000
        const val FRAME = 0xC00000 or 0x40000 or 0x10000 or WS_MAXIMIZE      // bilah judul, tepi pengubah ukuran, tombol maksimal, keadaan maksimal
        const val SWP_FRAMECHANGED = 0x20
        const val SWP_NOOWNERZORDER = 0x200
        const val SWP_REFRAME = 0x37                                         // hanya hitung ulang bingkai
        const val SQUARE = 1
        const val ROUND = 2
        val user: User by lazy { Native.load("user32", User::class.java) }
    }
}
