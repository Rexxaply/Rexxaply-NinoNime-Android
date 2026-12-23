package com.ninonime.desktop.platform

import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.FilenameFilter

/** Jendela pilih berkas bawaan Windows. null = dibatalkan. */
object FilePick {
    fun open(title: String, vararg ends: String): File? = show(title, FileDialog.LOAD) {
        // Windows membaca pola lewat nama berkas, sistem lain lewat penyaring
        file = ends.joinToString(";") { "*.$it" }
        filenameFilter = FilenameFilter { _, n -> ends.any { n.endsWith(".$it", true) } }
    }
    fun save(title: String, name: String): File? = show(title, FileDialog.SAVE) { file = name }

    private fun show(title: String, mode: Int, set: FileDialog.() -> Unit): File? {
        val d = FileDialog(null as Frame?, title, mode)
        return try { d.set(); d.isAlwaysOnTop = WindowControl.pinned; d.isVisible = true; d.file?.let { File(d.directory, it) } } finally { d.dispose() }
    }
}
