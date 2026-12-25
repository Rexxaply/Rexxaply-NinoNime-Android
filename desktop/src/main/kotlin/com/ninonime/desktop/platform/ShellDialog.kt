package com.ninonime.desktop.platform

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.platform.win32.COM.Unknown
import com.sun.jna.platform.win32.Guid.GUID
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import java.awt.EventQueue
import java.awt.KeyboardFocusManager
import java.awt.Toolkit
import java.awt.Window
import java.io.File
import kotlin.concurrent.thread

/**
 * Jendela pilih berkas Explorer yang utuh (IFileDialog): bilah alamat, pencarian, OneDrive, dan pratinjau. Jendela dari Java (FileDialog)
 * masih memakai tampilan Windows XP. Melempar galat bila tidak bisa dibuka; null = dibatalkan pengguna.
 */
internal object ShellDialog {
    private val OPEN = GUID("{DC1C5A9C-E88A-4DDE-A5A1-60F82A20AEF7}")
    private val SAVE = GUID("{C0B4E2F3-BA21-4773-8DBA-335EC946EB8B}")
    private val DIALOG = GUID("{42F85136-DB7E-439C-85F1-E4075D135FC8}")

    // urutan fungsi IFileDialog dan IShellItem di shobjidl.h
    private const val SHOW = 3
    private const val SET_TYPES = 4
    private const val SET_OPTIONS = 9
    private const val GET_OPTIONS = 10
    private const val SET_NAME = 15
    private const val SET_TITLE = 17
    private const val GET_RESULT = 20
    private const val SET_EXTENSION = 22
    private const val DISPLAY_NAME = 5

    private const val OVERWRITE = 0x2
    private const val KEEP_FOLDER = 0x8          // folder kerja aplikasinya tidak ikut berpindah
    private const val REAL_FILES = 0x40
    private const val PATH_EXISTS = 0x800
    private const val FILE_EXISTS = 0x1000
    private const val FULL_PATH = 0x80058000.toInt()
    private const val CANCELLED = 0x800704C7.toInt()

    fun open(title: String, ends: List<String>): File? = show { ask(it, OPEN, title, FILE_EXISTS, null, ends) }
    fun save(title: String, name: String): File? = show { ask(it, SAVE, title, OVERWRITE, name, emptyList()) }

    /** Jendelanya punya utas sendiri seperti yang diminta Windows. Selama terbuka, halaman di belakangnya tetap digambar. */
    private fun show(work: (Pointer?) -> File?): File? {
        val owner = (KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow ?: Window.getWindows().firstOrNull { it.isShowing })?.let { Pointer(Native.getWindowID(it)) }
        DarkShell.use()
        if (!EventQueue.isDispatchThread()) return work(owner)
        var found: Result<File?>? = null
        val wait = Toolkit.getDefaultToolkit().systemEventQueue.createSecondaryLoop()
        // dimulai dari dalam penantiannya, jadi tidak mungkin selesai sebelum ditunggu
        EventQueue.invokeLater { thread(isDaemon = true, name = "pilih-berkas") { try { found = runCatching { work(owner) } } finally { wait.exit() } } }
        wait.enter()
        return (found ?: error("jendela berkas tidak terbuka")).getOrThrow()
    }

    private fun ask(owner: Pointer?, kind: GUID, title: String, extra: Int, name: String?, ends: List<String>): File? {
        val ole = Ole32.INSTANCE
        ok(ole.CoInitializeEx(null, 0x2 or 0x4).toInt())        // utas berjendela, tanpa DDE lama
        try {
            val made = PointerByReference(); ok(ole.CoCreateInstance(kind, null, 1, DIALOG, made).toInt())
            val d = Com(made.value)
            try {
                val now = IntByReference(); ok(d.call(GET_OPTIONS, now))
                ok(d.call(SET_OPTIONS, now.value or REAL_FILES or PATH_EXISTS or KEEP_FOLDER or extra))
                ok(d.call(SET_TITLE, WString(title)))
                if (name != null) { ok(d.call(SET_NAME, WString(name))); ok(d.call(SET_EXTENSION, WString(name.substringAfterLast('.')))) }
                val types = if (ends.isEmpty()) null else Types(ends)
                if (types != null) ok(d.call(SET_TYPES, 1, types.spec))
                val end = d.call(SHOW, owner)
                types?.keep()
                if (end == CANCELLED) return null
                ok(end)
                val got = PointerByReference(); ok(d.call(GET_RESULT, got))
                val item = Com(got.value)
                try {
                    val path = PointerByReference(); ok(item.call(DISPLAY_NAME, FULL_PATH, path))
                    return try { File(path.value.getWideString(0)) } finally { ole.CoTaskMemFree(path.value) }
                } finally { item.Release() }
            } finally { d.Release() }
        } finally { ole.CoUninitialize() }
    }

    private fun ok(code: Int) { if (code < 0) error("Windows menolak: 0x${Integer.toHexString(code)}") }

    /** Jenis berkas yang ditampilkan: sepasang tulisan (nama, pola). Memorinya dipegang sampai jendelanya tertutup. */
    private class Types(ends: List<String>) {
        private val name = wide(ends.joinToString(", ") { it.uppercase() })
        private val pattern = wide(ends.joinToString(";") { "*.$it" })
        val spec = Memory(2L * Native.POINTER_SIZE).apply { setPointer(0, name); setPointer(Native.POINTER_SIZE.toLong(), pattern) }
        fun keep() { java.lang.ref.Reference.reachabilityFence(this) }
        private fun wide(s: String) = Memory((s.length + 1) * 2L).apply { setWideString(0, s) }
    }

    private class Com(p: Pointer) : Unknown(p) { fun call(slot: Int, vararg a: Any?): Int = _invokeNativeInt(slot, arrayOf(pointer, *a)) }
}
