package com.ninonime.desktop.ui.reader

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.hovered

/** Penggeser tipis. [value] 0..1; [onDone] dipanggil saat dilepas. */
@Composable
internal fun Slide(value: Float, desc: String, modifier: Modifier = Modifier, onDone: (Float) -> Unit = {}, onChange: (Float) -> Unit) {
    val change by rememberUpdatedState(onChange); val done by rememberUpdatedState(onDone)
    val src = remember { MutableInteractionSource() }
    val grow by animateFloatAsState(if (src.hovered()) 1f else 0f)
    Canvas(modifier.height(30.dp).semantics { contentDescription = desc }.hoverable(src).pointerHoverIcon(PointerIcon.Hand).pointerInput(Unit) {
        awaitEachGesture {
            fun at(x: Float) = (x / size.width).coerceIn(0f, 1f)
            val d = awaitFirstDown(); var v = at(d.position.x); d.consume(); change(v)
            drag(d.id) { v = at(it.position.x); it.consume(); change(v) }
            done(v)
        }
    }) {
        val h = (4 + 2 * grow).dp.toPx(); val y = (size.height - h) / 2; val x = size.width * value.coerceIn(0f, 1f)
        drawRoundRect(Color.White.copy(alpha = .22f), Offset(0f, y), Size(size.width, h), CornerRadius(h / 2))
        drawRoundRect(Nn.Red, Offset(0f, y), Size(x, h), CornerRadius(h / 2))
        drawCircle(Color.White, (5 + 2.5f * grow).dp.toPx(), Offset(x.coerceIn(h, size.width - h), size.height / 2))
    }
}
