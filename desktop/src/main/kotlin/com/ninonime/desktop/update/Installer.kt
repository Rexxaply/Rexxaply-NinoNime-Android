package com.ninonime.desktop.update

import com.ninonime.desktop.platform.Dirs
import java.io.File

/** Menjalankan pemasang yang sudah diunduh. Pemasang itu yang menutup aplikasi ini, memasang, lalu membukanya lagi (lihat desktop/pemasang.iss). */
object Installer {
    private val home: File? = System.getProperty("jpackage.app-path")?.let { File(it).parentFile }

    /** false = versi portabel atau dijalankan dari kode sumber: tidak ada pemasangan yang bisa diganti. */
    val installed: Boolean get() = home != null && File(home, "unins000.exe").isFile

    /** Sidik jari berkas yang jarang berganti (runtime, pustaka, mpv, aset), ditulis desktop/dasar.ps1; "" = tidak diketahui. */
    val base: String by lazy { runCatching { File(home, "app/dasar.txt").readText().trim() }.getOrDefault("") }

    /** Berkas lama dibuang sebelum yang baru disalin, jadi ruangnya dipastikan cukup dulu. */
    fun roomy(): Boolean = (home?.usableSpace ?: 0L) > 500L shl 20

    fun start(setup: File): Process = ProcessBuilder(
        setup.path, "/VERYSILENT", "/SUPPRESSMSGBOXES", "/NORESTART", "/TASKS=", "/UPDATE=1", "/LOG=${File(Dirs.cache, "pembaruan.log").path}",
    ).start()
}
