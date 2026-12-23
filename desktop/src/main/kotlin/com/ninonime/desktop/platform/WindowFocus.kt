package com.ninonime.desktop.platform

import java.awt.Component
import java.awt.Container
import java.awt.Window

/** Membawa jendela ke depan sekaligus mengembalikan papan ketik ke isinya. */
object WindowFocus {
    /** Fokus diberikan ke permukaan Compose, bukan ke bingkai jendelanya: bingkai menelan semua tombol. */
    fun claim(window: Window) { window.toFront(); (keys(window) ?: window).requestFocus() }

    private fun keys(c: Component): Component? {
        if (c !is Window && c.isShowing && c.isFocusable && c.keyListeners.isNotEmpty()) return c
        return (c as? Container)?.components?.firstNotNullOfOrNull(::keys)
    }
}
