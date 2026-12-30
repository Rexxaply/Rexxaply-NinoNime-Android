package com.ninonime.desktop.platform

import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg

/** Menyala diam-diam bersama Windows ([ARG] = tanpa jendela, hanya ikon di dekat jam). */
object Startup {
    const val ARG = "--diam"
    /** Dibuka dari tautan ninonime:// di browser (didaftarkan pemasang.iss), misalnya tombol di halaman verifikasi email. */
    const val LINK = "--tautan"
    private const val KEY = "Software\\Microsoft\\Windows\\CurrentVersion\\Run"
    private const val NAME = "NinoNime"
    private val exe: String? get() = System.getProperty("jpackage.app-path")

    /** Hanya untuk versi yang dipasang di Windows. */
    val available: Boolean get() = isWindows && exe != null

    val on: Boolean get() = available && runCatching { Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, KEY, NAME) }.getOrDefault(false)

    /** Isi tautan ditulis situs mana pun, jadi tidak pernah dibaca sebagai perintah: tautan hanya memunculkan aplikasinya. */
    fun args(all: Array<String>): Array<String> = if (all.firstOrNull() == LINK) emptyArray() else all

    fun set(yes: Boolean): Boolean = runCatching {
        if (yes) Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, KEY, NAME, "\"$exe\" $ARG")
        else if (on) Advapi32Util.registryDeleteValue(WinReg.HKEY_CURRENT_USER, KEY, NAME)
    }.isSuccess
}
