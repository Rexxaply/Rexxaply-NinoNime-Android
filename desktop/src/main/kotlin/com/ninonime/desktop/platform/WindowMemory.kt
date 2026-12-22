package com.ninonime.desktop.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.rememberWindowState
import com.ninonime.desktop.boot.Boot
import java.awt.GraphicsEnvironment
import java.awt.Rectangle

/** Mengingat ukuran, letak, dan keadaan penuh jendela terakhir. */
object WindowMemory {
    private fun sp() = Boot.context.getSharedPreferences("jendela", 0)

    @Composable
    fun remember(): WindowState {
        val p = sp()
        val w = p.getInt("w", 1360); val h = p.getInt("h", 840)
        val x = p.getInt("x", Int.MIN_VALUE); val y = p.getInt("y", Int.MIN_VALUE)
        return rememberWindowState(
            placement = if (p.getBoolean("max", false)) WindowPlacement.Maximized else WindowPlacement.Floating,
            size = DpSize(w.dp, h.dp),
            // monitor kedua yang sudah dicabut: kembali ke tengah layar utama
            position = if (visible(x, y, w, h)) WindowPosition(x.dp, y.dp) else WindowPosition.PlatformDefault,
        )
    }

    private fun visible(x: Int, y: Int, w: Int, h: Int): Boolean {
        if (x == Int.MIN_VALUE) return false
        val r = Rectangle(x + 40, y, w - 80, 40)
        return GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.any { it.defaultConfiguration.bounds.intersects(r) }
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
