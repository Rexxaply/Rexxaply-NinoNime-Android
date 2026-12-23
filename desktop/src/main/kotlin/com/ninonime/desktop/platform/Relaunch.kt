package com.ninonime.desktop.platform

import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.link.Link
import java.awt.Window
import javax.swing.JOptionPane
import kotlin.system.exitProcess

/** Galat yang menghentikan tampilan: dijelaskan dengan bahasa biasa, lalu aplikasinya dibuka ulang. */
internal object Relaunch {
    private var asked = false

    fun after(window: Window) {
        if (asked) return
        asked = true
        val again = JOptionPane.showConfirmDialog(window, "NinoNime mengalami galat dan perlu dibuka ulang.\nCatatannya bisa disalin dari halaman Akun.", "NinoNime", JOptionPane.OK_CANCEL_OPTION, JOptionPane.ERROR_MESSAGE) == JOptionPane.OK_OPTION
        runCatching { Boot.stop() }; runCatching { Link.stop() }
        SingleInstance.release()
        if (again) System.getProperty("jpackage.app-path")?.let { runCatching { ProcessBuilder(it).start() } }
        exitProcess(0)      // angka lain membuat peluncurnya memunculkan kotak galatnya sendiri
    }
}
