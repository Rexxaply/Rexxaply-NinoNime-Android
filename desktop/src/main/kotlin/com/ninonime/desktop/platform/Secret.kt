package com.ninonime.desktop.platform

import com.sun.jna.platform.win32.Crypt32Util

/** Mengunci berkas (berisi sesi login) ke akun Windows pemakainya, jadi salinannya tidak bisa dibuka di PC atau akun lain. */
object Secret {
    fun protect(b: ByteArray): ByteArray = if (isWindows) Crypt32Util.cryptProtectData(b) else b
    fun open(b: ByteArray): ByteArray = if (isWindows) Crypt32Util.cryptUnprotectData(b) else b
}
