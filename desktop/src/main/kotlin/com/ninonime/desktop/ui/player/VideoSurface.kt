package com.ninonime.desktop.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.graphics.Color
import com.sun.jna.Native
import java.awt.Canvas
import java.awt.Graphics

/** Tempat mpv menggambar: jendela Windows sungguhan di dalam jendela aplikasi, selalu berada di atas isi Compose. */
@Composable
fun VideoSurface(modifier: Modifier, onReady: (Long) -> Unit) = SwingPanel(Color.Black, { VideoCanvas(onReady) }, modifier)

private class VideoCanvas(private val onReady: (Long) -> Unit) : Canvas() {
    init { background = java.awt.Color.BLACK }
    override fun addNotify() { super.addNotify(); onReady(Native.getComponentID(this)) }
    // isinya milik mpv; AWT tidak ikut mengecat
    override fun update(g: Graphics) = Unit
    override fun paint(g: Graphics) = Unit
}
