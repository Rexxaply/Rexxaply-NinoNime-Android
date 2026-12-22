package com.ninonime.desktop.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.rememberWindowState
import com.ninonime.desktop.boot.Boot
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Toolkit

/** Ukuran jendela yang diminta, dibatasi ruang layar yang ada. */
internal fun fitWindow(w: Int, h: Int, roomW: Int, roomH: Int) = minOf(w, roomW).coerceAtLeast(MIN_SIZE) to minOf(h, roomH).coerceAtLeast(MIN_SIZE)

const val MIN_SIZE = 420

/** Mengingat ukuran, letak, dan keadaan penuh jendela terakhir. */
object WindowMemory {
    private fun sp() = Boot.context.getSharedPreferences("jendela", 0)

    @Composable
    fun remember(): WindowState {
        val p = sp()
        val x = p.getInt("x", Int.MIN_VALUE); val y = p.getInt("y", Int.MIN_VALUE)
        val seen = visible(x, y, p.getInt("w", 1360))
        // tidak pernah lebih besar dari layar tempat jendelanya dibuka (di luar taskbar)
        val room = if (seen) roomAt(x, y) else GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
        val (w, h) = fitWindow(p.getInt("w", 1360), p.getInt("h", 840), room.width, room.height)
        return rememberWindowState(
            placement = if (p.getBoolean("max", false)) WindowPlacement.Maximized else WindowPlacement.Floating,
            size = DpSize(w.dp, h.dp),
            // monitor kedua yang sudah dicabut: kembali ke tengah layar utama
            position = if (seen) WindowPosition(x.coerceIn(room.x, maxOf(room.x, room.x + room.width - w)).dp, y.coerceIn(room.y, maxOf(room.y, room.y + room.height - h)).dp) else WindowPosition(Alignment.Center),
        )
    }

    private fun screens() = GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration }

    private fun visible(x: Int, y: Int, w: Int) = x != Int.MIN_VALUE && Rectangle(x + 40, y, w - 80, 40).let { bar -> screens().any { it.bounds.intersects(bar) } }

    private fun roomAt(x: Int, y: Int): Rectangle {
        val at = screens().let { all -> all.firstOrNull { it.bounds.contains(x + 60, y + 10) } ?: all.first { it.bounds.intersects(Rectangle(x, y, 4000, 40)) } }
        val b = at.bounds; val i = Toolkit.getDefaultToolkit().getScreenInsets(at)
        return Rectangle(b.x + i.left, b.y + i.top, b.width - i.left - i.right, b.height - i.top - i.bottom)
    }

    fun save(s: WindowState) {
        val e = sp().edit().putBoolean("max", s.placement == WindowPlacement.Maximized)
        if (s.placement == WindowPlacement.Floating) {
            e.putInt("w", s.size.width.value.toInt()).putInt("h", s.size.height.value.toInt())
            if (s.position.isSpecified) e.putInt("x", s.position.x.value.toInt()).putInt("y", s.position.y.value.toInt())
        }
        e.commit()
    }
}
