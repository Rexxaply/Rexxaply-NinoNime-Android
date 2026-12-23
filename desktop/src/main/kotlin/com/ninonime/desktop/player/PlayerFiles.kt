package com.ninonime.desktop.player

import com.ninonime.desktop.platform.Dirs
import java.io.File

/** Letak mpv yang ikut dipasang bersama aplikasi. */
internal object PlayerFiles {
    val work: File by lazy { File(Dirs.cache, "pemutar").apply { mkdirs() } }

    /** Namanya sendiri (bukan mpv.exe) supaya pemasang bisa menutupnya tanpa menyentuh mpv milik pengguna. */
    val mpv: File? get() = listOfNotNull(
        System.getenv("NINO_MPV")?.let(::File),
        System.getProperty("compose.application.resources.dir")?.let { File(it, "mpv/NinoNimeVideo.exe") },
    ).firstOrNull { it.isFile }
}
