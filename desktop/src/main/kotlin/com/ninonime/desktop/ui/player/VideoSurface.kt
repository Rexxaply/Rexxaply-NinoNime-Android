package com.ninonime.desktop.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.graphics.Color
import com.sun.jna.Native
import java.awt.Canvas
import java.awt.Cursor
import java.awt.Graphics
import java.awt.Point
import java.awt.Toolkit
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import java.awt.image.BufferedImage

/** Gerakan tetikus di atas video, dalam piksel layar. */
interface VideoPointer {
    fun move(x: Int, y: Int)
    /** Tombol kiri ditekan atau dilepas di titik itu. */
    fun press(x: Int, y: Int, down: Boolean)
    fun wheel(up: Boolean)
    fun leave()
    fun back()
}

/** Tempat mpv menggambar: jendela Windows sungguhan di dalam jendela aplikasi, selalu berada di atas isi Compose. */
@Composable
fun VideoSurface(modifier: Modifier, cursor: Boolean, pointer: VideoPointer, onReady: (Long) -> Unit) =
    SwingPanel(Color.Black, { VideoCanvas(pointer, onReady) }, modifier) { it.cursor = if (cursor) Cursor.getDefaultCursor() else VideoCanvas.NONE }

/** Di Windows jendela mpv yang tertanam tidak menerima masukan; semuanya sampai di sini dan diteruskan lewat [pointer]. */
private class VideoCanvas(pointer: VideoPointer, private val onReady: (Long) -> Unit) : Canvas() {
    init {
        background = java.awt.Color.BLACK
        isFocusable = false         // papan ketik tetap milik aplikasinya
        val mouse = object : MouseAdapter() {
            private fun at(e: MouseEvent, block: (Int, Int) -> Unit) { val t = graphicsConfiguration.defaultTransform; block((e.x * t.scaleX).toInt(), (e.y * t.scaleY).toInt()) }
            override fun mouseMoved(e: MouseEvent) = at(e, pointer::move)
            override fun mouseDragged(e: MouseEvent) = at(e, pointer::move)
            override fun mouseEntered(e: MouseEvent) = at(e, pointer::move)
            override fun mouseExited(e: MouseEvent) = pointer.leave()
            override fun mousePressed(e: MouseEvent) { if (e.button == MouseEvent.BUTTON1) at(e) { x, y -> pointer.press(x, y, true) } else if (e.button == 4) pointer.back() }
            override fun mouseReleased(e: MouseEvent) { if (e.button == MouseEvent.BUTTON1) at(e) { x, y -> pointer.press(x, y, false) } }
            override fun mouseWheelMoved(e: MouseWheelEvent) = pointer.wheel(e.preciseWheelRotation < 0)
        }
        addMouseListener(mouse); addMouseMotionListener(mouse); addMouseWheelListener(mouse)
    }

    override fun addNotify() { super.addNotify(); onReady(Native.getComponentID(this)) }
    // isinya milik mpv; AWT tidak ikut mengecat
    override fun update(g: Graphics) = Unit
    override fun paint(g: Graphics) = Unit

    companion object { val NONE: Cursor by lazy { Toolkit.getDefaultToolkit().createCustomCursor(BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), Point(0, 0), "kosong") } }
}
