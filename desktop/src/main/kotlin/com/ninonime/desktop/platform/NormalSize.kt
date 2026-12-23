package com.ninonime.desktop.platform

import java.awt.Frame
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent

/**
 * Mengingat ukuran jendela sebelum dimaksimalkan. Bila jendelanya pernah dibuat seukuran layar, Windows menganggap ukuran sebesar layar itulah ukuran biasanya, sehingga
 * tombol kembalikan ukuran tidak mengubah apa pun; [restore] memulihkannya.
 */
class NormalSize(private val window: Frame) {
    private var last: Rectangle? = null
    private val watch = object : ComponentAdapter() {
        override fun componentResized(e: ComponentEvent) = note()
        override fun componentMoved(e: ComponentEvent) = note()
    }
    init { note(); window.addComponentListener(watch) }

    /** Ukuran sebelum jendelanya tampil bukan pilihan siapa pun, jadi tidak dicatat. */
    private fun note() { val b = window.bounds; if (window.isShowing && window.extendedState == Frame.NORMAL && !filling(b)) last = b }
    fun stop() = window.removeComponentListener(watch)

    /** Dipanggil sesudah jendelanya kembali ke keadaan biasa. */
    fun restore() { if (window.extendedState == Frame.NORMAL && filling(window.bounds)) window.bounds = last ?: smaller(room()) }

    private fun room(): Rectangle { val c = window.graphicsConfiguration; val b = c.bounds; val i = Toolkit.getDefaultToolkit().getScreenInsets(c); return Rectangle(b.x + i.left, b.y + i.top, b.width - i.left - i.right, b.height - i.top - i.bottom) }
    private fun filling(b: Rectangle) = room().let { b.width >= it.width && b.height >= it.height }
    private fun smaller(r: Rectangle) = Rectangle(r.x + r.width / 8, r.y + r.height / 8, r.width * 3 / 4, r.height * 3 / 4)
}
