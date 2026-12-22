package com.ninonime.desktop.nav

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

/** Pintasan papan ketik: Ctrl+K cari, Esc / Alt+Kiri kembali, Ctrl+1..5 menu. */
fun Navigator.handleKey(e: KeyEvent): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    if (e.isCtrlPressed) {
        val n = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five).indexOf(e.key)
        return when { e.key == Key.K -> { search(); true }; n >= 0 -> { open(Tab.entries[n]); true }; else -> false }
    }
    return if (e.key == Key.Escape || e.isAltPressed && e.key == Key.DirectionLeft) back() else false
}
