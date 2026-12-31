package com.ninonime.desktop.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.nav.InputKind
import com.ninonime.desktop.theme.Nn

/** Bentuk kartu bersampul: sudut atasnya bulat, bawahnya hampir siku supaya huruf judul di tepi kiri tidak terpotong. */
fun titled(radius: Float) = RoundedCornerShape(radius.dp, radius.dp, 4.dp, 4.dp)

/** Bisa diklik dengan tetikus maupun papan ketik: menyusut sedikit saat ditekan, dan bercahaya emas saat dipilih lewat Tab. */
fun Modifier.press(source: MutableInteractionSource, shape: Shape, enabled: Boolean = true, role: Role = Role.Button, cut: Boolean = true, onClick: () -> Unit) = composed {
    val down by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (down) .97f else 1f, spring(dampingRatio = .55f, stiffness = 700f))
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .focusGlow(source, shape)
        .then(if (cut) Modifier.clip(shape) else Modifier)
        .hoverable(source)
        .clickable(source, null, enabled, role = role, onClick = onClick)
        .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
}

/** Klik kanan; [onPress] menerima letaknya di dalam elemen ini. */
fun Modifier.rightPress(onPress: (Offset) -> Unit) = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent()
            if (e.type == PointerEventType.Press && e.buttons.isSecondaryPressed) e.changes.first().let { it.consume(); onPress(it.position) }
        }
    }
}

/** Cincin emas di luar bentuknya dengan cahaya yang memudar; hanya untuk pengguna papan ketik. */
fun Modifier.focusGlow(source: MutableInteractionSource, shape: Shape) = composed {
    val focused by source.collectIsFocusedAsState()
    val on by animateFloatAsState(if (focused && InputKind.keyboard) 1f else 0f, spring(dampingRatio = .6f, stiffness = 420f))
    drawWithContent {
        drawContent()
        if (on > .01f) for ((far, alpha) in listOf(3f to 1f, 6f to .38f, 9f to .16f)) {
            val g = far.dp.toPx() * on
            val o = shape.createOutline(Size(size.width + 2 * g, size.height + 2 * g), layoutDirection, this)
            translate(-g, -g) { drawOutline(o, Nn.Gold, alpha * on.coerceAtMost(1f), Stroke(2.dp.toPx())) }
        }
    }
}

@Composable
fun MutableInteractionSource.hovered(): Boolean { val h by collectIsHoveredAsState(); return h }
