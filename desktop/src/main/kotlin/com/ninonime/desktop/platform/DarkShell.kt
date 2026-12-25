package com.ninonime.desktop.platform

import com.sun.jna.Function
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.WinReg

/**
 * Jendela milik Windows yang dibuka aplikasi (pilih berkas) ikut gelap seperti aplikasinya. Caranya sama dengan peramban: fungsi uxtheme
 * yang hanya punya nomor, ada sejak Windows 10 1903. Di Windows yang lebih lama dibiarkan terang.
 */
internal object DarkShell {
    private const val BUILD_1903 = 18362
    private const val SET_APP_MODE = 135
    private const val REFRESH = 104
    private const val ALWAYS_DARK = 2

    private val done by lazy {
        runCatching {
            val build = Advapi32Util.registryGetStringValue(WinReg.HKEY_LOCAL_MACHINE, "SOFTWARE\\Microsoft\\Windows NT\\CurrentVersion", "CurrentBuildNumber").toInt()
            if (build < BUILD_1903) return@runCatching
            val k = Kernel32.INSTANCE; val lib = k.LoadLibraryEx("uxtheme.dll", null, 0x800) ?: return@runCatching
            Function.getFunction(k.GetProcAddress(lib, SET_APP_MODE)).invokeInt(arrayOf(ALWAYS_DARK))
            Function.getFunction(k.GetProcAddress(lib, REFRESH)).invokeVoid(emptyArray())
        }.onFailure { Crash.note("jendela gelap", it) }
    }
    fun use() { if (isWindows) done }
}
