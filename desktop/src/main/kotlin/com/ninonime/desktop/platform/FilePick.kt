package com.ninonime.desktop.platform

import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.FilenameFilter

/** Jendela pilih berkas bawaan sistem. null = dibatalkan. */
object FilePick {
    fun open(title: String, vararg ends: String): File? = explorer({ ShellDialog.open(title, ends.toList()) }) {
        show(title, FileDialog.LOAD) {
            // Windows membaca pola lewat nama berkas, sistem lain lewat penyaring
            file = ends.joinToString(";") { "*.$it" }
            filenameFilter = FilenameFilter { _, n -> ends.any { n.endsWith(".$it", true) } }
        }
    }
    fun save(title: String, name: String): File? = explorer({ ShellDialog.save(title, name) }) { show(title, FileDialog.SAVE) { file = name } }

    /** Jendela Explorer yang utuh; bila Windows menolaknya, jendela lama dari Java tetap bisa dipakai. */
    private fun explorer(new: () -> File?, old: () -> File?): File? =
        if (!isWindows) old() else runCatching(new).getOrElse { Crash.note("pilih berkas", it); old() }

    private fun show(title: String, mode: Int, set: FileDialog.() -> Unit): File? {
        val d = FileDialog(null as Frame?, title, mode)
        return try { d.set(); d.isAlwaysOnTop = WindowControl.pinned; d.isVisible = true; d.file?.let { File(d.directory, it) } } finally { d.dispose() }
    }
}
