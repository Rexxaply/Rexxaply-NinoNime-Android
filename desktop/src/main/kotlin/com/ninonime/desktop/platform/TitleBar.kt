package com.ninonime.desktop.platform

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.win32.StdCallLibrary
import java.awt.Window
import java.util.concurrent.ConcurrentHashMap

/**
 * Menghilangkan bilah judul Windows tanpa kehilangan yang lain: bayangan, sudut bulat, Snap (Win + panah, atau digeser ke tepi layar), dan
 * ubah ukuran dari tepi tetap milik Windows. Caranya sama dengan Windows Terminal: bagian atas bingkai ikut dijadikan isi jendela
 * (WM_NCCALCSIZE). Bila ada yang gagal, bilah judul aslinya tetap dipakai.
 */
object TitleBar {
    private const val GWL_STYLE = -16
    private const val GWLP_WNDPROC = -4
    private const val WS_CAPTION = 0xC00000
    private const val WM_NCCALCSIZE = 0x83
    private const val WM_NCDESTROY = 0x82
    private const val WM_SYSCOMMAND = 0x112
    private const val WM_FRAME = 0x8000 + 0x4E      // pesan sendiri: geser atau ubah ukuran harus dimulai di utas jendelanya
    private const val SM_CYSIZEFRAME = 33
    private const val SM_CXPADDEDBORDER = 92
    private const val SWP_REFRAME = 0x37            // hanya hitung ulang bingkai: letak, ukuran, dan urutan jendela tetap
    internal const val MOVE = 0xF012L               // SC_MOVE oleh tetikus
    internal const val SIZE_TOP = 0xF003L           // SC_SIZE dari tepi atas

    private fun interface Proc : StdCallLibrary.StdCallCallback { fun callback(h: Pointer?, msg: Int, w: Pointer?, l: Pointer?): Pointer? }

    @Suppress("FunctionName")
    private interface User : StdCallLibrary {
        fun SetWindowLongPtrW(h: Pointer, index: Int, proc: Proc): Pointer?
        fun CallWindowProcW(prev: Pointer, h: Pointer?, msg: Int, w: Pointer?, l: Pointer?): Pointer?
        fun GetWindowLongW(h: Pointer, index: Int): Int
        fun SetWindowPos(h: Pointer, after: Pointer?, x: Int, y: Int, w: Int, hh: Int, flags: Int): Boolean
        fun PostMessageW(h: Pointer, msg: Int, w: Pointer?, l: Pointer?): Boolean
        fun ReleaseCapture(): Boolean
        fun IsZoomed(h: Pointer): Boolean
        fun MonitorFromWindow(h: Pointer, flags: Int): Pointer?
        fun GetMonitorInfoW(monitor: Pointer, info: Pointer): Boolean
        fun GetDpiForWindow(h: Pointer): Int
        fun GetSystemMetricsForDpi(index: Int, dpi: Int): Int
    }

    private val user by lazy { Native.load("user32", User::class.java) }
    private val kept = ConcurrentHashMap<Long, Proc>()      // tidak boleh dibuang selama Windows masih memanggilnya

    private fun handle(w: Window) = Pointer(Native.getWindowID(w))

    /** true = bilahnya hilang dan tombol jendelanya harus digambar aplikasi. */
    fun hide(window: Window): Boolean = isWindows && runCatching {
        val h = handle(window); val id = Pointer.nativeValue(h)
        if (kept.containsKey(id)) return true
        var prev: Pointer? = null
        val proc = Proc { hh, msg, w, l ->
            val p = prev
            when {
                p == null -> null
                msg == WM_NCCALCSIZE && w != null && l != null && hh != null -> {
                    val asked = l.getIntArray(0, 4)
                    val r = user.CallWindowProcW(p, hh, msg, w, l)
                    val room = monitor(hh)
                    if (r == null) when {
                        // layar penuh: seukuran monitor, tanpa bingkai di sisi mana pun
                        room != null && room.contentEquals(asked) -> l.write(0, asked, 0, 4)
                        // jendela yang dimaksimalkan melewati tepi layar setebal bingkainya, jadi bagian itu tetap disisihkan. Dilihat juga dari
                        // letaknya: sepulang dari layar penuh Windows belum tentu menandainya "dimaksimalkan" lagi
                        captioned(hh) -> l.setInt(4, asked[1] + if (user.IsZoomed(hh) || room != null && asked[0] < room[0] && asked[1] < room[1] && asked[2] > room[2]) border(hh) else 0)
                    }
                    r
                }
                msg == WM_FRAME -> { user.ReleaseCapture(); user.CallWindowProcW(p, hh, WM_SYSCOMMAND, w, null) }
                msg == WM_NCDESTROY -> { val r = user.CallWindowProcW(p, hh, msg, w, l); kept.remove(id); r }
                else -> user.CallWindowProcW(p, hh, msg, w, l)
            }
        }
        prev = current(h) ?: return false
        kept[id] = proc
        if (user.SetWindowLongPtrW(h, GWLP_WNDPROC, proc) == null) { kept.remove(id); return false }
        user.SetWindowPos(h, null, 0, 0, 0, 0, SWP_REFRAME)
        true
    }.onFailure { Crash.note("bilah judul", it) }.getOrDefault(false)

    @Suppress("FunctionName")
    private interface Reader : StdCallLibrary { fun GetWindowLongPtrW(h: Pointer, index: Int): Pointer? }
    /** Dibaca sebelum diganti: pesan bisa datang di antara keduanya. */
    private fun current(h: Pointer) = Native.load("user32", Reader::class.java).GetWindowLongPtrW(h, GWLP_WNDPROC)

    /** Batas monitor tempat jendelanya berada: kiri, atas, kanan, bawah. */
    private fun monitor(h: Pointer): IntArray? {
        val info = Memory(40).apply { clear(); setInt(0, 40) }      // MONITORINFO: ukuran, luas monitor, luas kerja, tanda
        return if (user.GetMonitorInfoW(user.MonitorFromWindow(h, 2) ?: return null, info)) info.getIntArray(4, 4) else null
    }
    private fun captioned(h: Pointer) = user.GetWindowLongW(h, GWL_STYLE) and WS_CAPTION == WS_CAPTION
    private fun border(h: Pointer): Int { val dpi = user.GetDpiForWindow(h); return user.GetSystemMetricsForDpi(SM_CYSIZEFRAME, dpi) + user.GetSystemMetricsForDpi(SM_CXPADDEDBORDER, dpi) }

    internal fun send(window: Window, what: Long) { runCatching { user.PostMessageW(handle(window), WM_FRAME, Pointer(what), null) } }
}
