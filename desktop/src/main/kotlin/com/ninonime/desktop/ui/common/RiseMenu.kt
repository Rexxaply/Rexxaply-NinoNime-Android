package com.ninonime.desktop.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.ninonime.desktop.theme.Nn

/** Satu pilihan di menu; [danger] = tidak bisa dibatalkan, ditulis merah. */
class MenuLine(val icon: String, val text: String, val danger: Boolean = false, val act: () -> Unit)

/**
 * Menu kecil yang naik dari bawah. [source] mencatat apakah tetikus sedang di atasnya. [modal] = menu klik kanan: menunggu dipilih atau
 * ditutup, dan bisa dijalankan dengan papan ketik.
 */
@Composable
fun RiseMenu(lines: List<MenuLine>, spot: MenuSpot, onClose: () -> Unit, modal: Boolean = false, source: MutableInteractionSource = remember { MutableInteractionSource() }) =
    Popup(spot, onClose, PopupProperties(focusable = modal)) {
        val up = remember { Animatable(0f) }; val shape = RoundedCornerShape(14.dp)
        LaunchedEffect(Unit) { up.animateTo(1f, spring(dampingRatio = .78f, stiffness = 620f)) }
        // jarak ke tombolnya bagian dari menu, jadi tetikus yang menyeberang pelan tidak menutupnya
        Box(Modifier.hoverable(source).padding(vertical = if (modal) 0.dp else 6.dp)) { Column(
            Modifier.graphicsLayer { val p = up.value; alpha = p.coerceIn(0f, 1f); translationY = (1 - p) * 16.dp.toPx(); scaleX = .95f + .05f * p; scaleY = scaleX; transformOrigin = TransformOrigin(.5f, 1f) }
                .width(164.dp).background(Nn.S2, shape).border(1.dp, Nn.Line, shape).padding(5.dp),
        ) { lines.forEach { l -> Line(l) { onClose(); l.act() } } } }
    }

@Composable
private fun Line(l: MenuLine, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }; val tint = if (l.danger) Nn.RedT else Nn.Tx
    Row(Modifier.fillMaxWidth().height(38.dp).press(src, RoundedCornerShape(10.dp), onClick = onClick).background(if (src.hovered()) Nn.Line else Nn.S2).padding(horizontal = 11.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
        Ic(l.icon, size = 17.dp, tint = if (l.danger) Nn.RedT else Nn.Soft)
        Text(l.text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = tint, maxLines = 1)
    }
}

/**
 * Letak menu di dalam jendela. Tanpa [point]: di atas tombolnya, atau di bawahnya bila tidak muat, rata kanan bila [end].
 * Dengan [point] (klik kanan, dihitung dari sudut elemennya): di dekat kursor.
 */
class MenuSpot(private val end: Boolean = false, private val point: IntOffset? = null) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val (w, h) = popupContentSize; val a = anchorBounds
        val x: Int; val y: Int
        if (point != null) {
            x = (a.left + point.x).let { if (it + w > windowSize.width - EDGE) it - w else it }
            y = (a.top + point.y).let { if (it + h > windowSize.height - EDGE) it - h else it }
        } else {
            x = if (end) a.right - w else a.left
            y = (a.top - h).let { if (it < EDGE) a.bottom else it }
        }
        return IntOffset(x.coerceIn(EDGE, maxOf(EDGE, windowSize.width - w - EDGE)), y.coerceIn(EDGE, maxOf(EDGE, windowSize.height - h - EDGE)))
    }
    override fun equals(other: Any?) = other is MenuSpot && other.end == end && other.point == point
    override fun hashCode() = 31 * end.hashCode() + point.hashCode()

    private companion object { const val EDGE = 8 }
}
