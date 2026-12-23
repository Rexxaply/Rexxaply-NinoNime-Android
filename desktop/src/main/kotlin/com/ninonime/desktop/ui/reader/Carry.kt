package com.ninonime.desktop.ui.reader

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import java.awt.MouseInfo
import java.awt.Window
import kotlin.math.abs

private const val SLOP = 6      // piksel layar; di bawah ini dianggap klik biasa

/** Menekan lalu menggeser halamannya memindahkan jendela, seperti jendela video melayang. Klik biasa tetap sampai ke halamannya. */
internal fun Modifier.carry(window: Window, on: Boolean): Modifier = if (!on) this else pointerInput(window) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (!currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
        // dihitung dari letak kursor di layar: koordinat di dalam jendela ikut bergeser bersama jendelanya
        val from = MouseInfo.getPointerInfo()?.location ?: return@awaitEachGesture
        val home = window.location; var moved = false
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            if (e.changes.none { it.pressed }) { if (moved) e.changes.forEach { it.consume() }; break }
            val now = MouseInfo.getPointerInfo()?.location ?: continue
            val dx = now.x - from.x; val dy = now.y - from.y
            if (!moved && abs(dx) < SLOP && abs(dy) < SLOP) continue
            moved = true
            window.setLocation(home.x + dx, home.y + dy)
            e.changes.forEach { it.consume() }
        }
    }
}
