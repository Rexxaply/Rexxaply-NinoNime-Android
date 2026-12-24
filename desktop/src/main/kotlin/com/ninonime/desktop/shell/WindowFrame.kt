package com.ninonime.desktop.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.platform.TitleBar
import com.ninonime.desktop.platform.WindowControl
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.theme.clear
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import java.awt.Cursor
import java.awt.Frame
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent

/** Jendela yang bilah judulnya sudah dihilangkan; tombol dan gerakan yang biasanya ada di sana dikerjakan aplikasi. */
class WindowFrame(private val window: Frame, private val onClose: () -> Unit) {
    var maximized by mutableStateOf(TitleBar.zoomed(window)); private set
    init {
        fun look() { maximized = TitleBar.zoomed(window) }
        window.addWindowStateListener { look() }
        window.addComponentListener(object : ComponentAdapter() { override fun componentResized(e: ComponentEvent) = look() })
    }
    // langsung ke jendelanya, bukan lewat catatan Compose: catatan yang tertinggal membuat klik pertama tidak berbuat apa-apa
    fun minimize() { window.extendedState = window.extendedState or Frame.ICONIFIED }
    fun toggle() { window.extendedState = if (TitleBar.zoomed(window)) Frame.NORMAL else Frame.MAXIMIZED_BOTH }
    fun close() = onClose()
    fun drag() = TitleBar.send(window, TitleBar.MOVE)
    fun stretch() = TitleBar.send(window, TitleBar.SIZE_TOP)
}

/** null = bilah judul bawaan masih ada (selain Windows, atau saat diuji). */
val LocalFrame = staticCompositionLocalOf<WindowFrame?> { null }

private const val EDGE = 5        // dp dari tepi atas untuk mengubah tinggi jendela
private const val TWICE = 400L

/**
 * Bagian atas jendela yang kosong bisa digeser seperti bilah judul, dan diklik dua kali untuk memaksimalkan. Dipasang di akar tampilan: yang
 * sudah ditangani isinya (tombol, kolom, gulir) tidak pernah sampai ke sini.
 */
fun Modifier.titleDrag(height: Float): Modifier = composed {
    val frame = LocalFrame.current ?: return@composed this
    if (WindowControl.full) return@composed this
    var edge by remember { mutableStateOf(false) }
    pointerHoverIcon(if (edge) PointerIcon(Cursor(Cursor.N_RESIZE_CURSOR)) else PointerIcon.Default, overrideDescendants = edge)
        .pointerInput(frame) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial); val c = e.changes.first()
                    edge = !frame.maximized && e.type != PointerEventType.Exit && c.position.y in 0f..EDGE.dp.toPx()
                    if (edge && e.type == PointerEventType.Press && e.buttons.isPrimaryPressed) { c.consume(); frame.stretch() }
                }
            }
        }
        .pointerInput(frame, height) {
            var last = 0L
            awaitEachGesture {
                val d = awaitFirstDown()
                if (!currentEvent.buttons.isPrimaryPressed || d.position.y > height.dp.toPx()) return@awaitEachGesture
                if (d.uptimeMillis - last < TWICE) { last = 0; frame.toggle(); return@awaitEachGesture }
                last = d.uptimeMillis
                while (true) {
                    val c = awaitPointerEvent().changes.first()
                    if (!c.pressed || c.isConsumed) break
                    if ((c.position - d.position).getDistance() > 3.dp.toPx()) { last = 0; frame.drag(); break }
                }
            }
        }
}

/** Kecilkan, maksimalkan, tutup. Redup selama tidak didekati supaya tidak merebut perhatian. */
@Composable
fun WindowButtons(modifier: Modifier = Modifier) {
    val frame = LocalFrame.current ?: return
    if (WindowControl.full) return
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        WindowButton("winmin", "Kecilkan jendela") { frame.minimize() }
        WindowButton(if (frame.maximized) "winback" else "winmax", if (frame.maximized) "Kembalikan ukuran jendela" else "Maksimalkan jendela") { frame.toggle() }
        WindowButton("x", "Tutup jendela", close = true) { frame.close() }
    }
}

@Composable
private fun WindowButton(icon: String, desc: String, close: Boolean = false, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val over = src.hovered()
    val bg by animateColorAsState((if (close) Color(0xFFC42B1C) else Color.White.copy(alpha = .1f)).let { if (over) it else it.clear() })
    Box(Modifier.size(42.dp, 34.dp).press(src, RoundedCornerShape(10.dp), onClick = onClick).background(bg), Alignment.Center) { Ic(icon, desc, 15.dp, if (over) Nn.Tx else Nn.Mu) }
}

/** Baris tipis khusus halaman menonton: videonya menutupi apa pun yang digambar di atasnya, jadi tombol jendelanya diberi tempat sendiri. */
@Composable
fun FrameStrip() {
    if (LocalFrame.current == null || WindowControl.full) return
    Row(Modifier.fillMaxWidth().height(FRAME_STRIP.dp).background(Color.Black), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)); WindowButtons() }
}
const val FRAME_STRIP = 34
