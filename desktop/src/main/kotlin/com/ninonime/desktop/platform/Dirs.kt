package com.ninonime.desktop.platform

import java.io.File

/** Data di AppData (Roaming), cache gambar di AppData (Local), terpisah dari folder pemasangan. */
object Dirs {
    private val home = System.getProperty("user.home")
    private fun env(name: String, fallback: String) = System.getenv(name)?.takeIf { it.isNotBlank() } ?: fallback
    val data: File by lazy { File(env("APPDATA", "$home/.config"), "NinoNime").apply { mkdirs() } }
    val cache: File by lazy { File(env("LOCALAPPDATA", "$home/.cache"), "NinoNime Cache").apply { mkdirs() } }
}
