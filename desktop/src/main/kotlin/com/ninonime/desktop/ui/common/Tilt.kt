package com.ninonime.desktop.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** Sampul miring halus mengikuti kursor, dengan kilau di titik yang disorot (seperti poster di Apple TV). */
fun Modifier.tilt(shape: Shape, strength: Float = 6f) = composed {
    // kartu yang belum pernah disorot tidak memasang animasi apa pun: di satu halaman bisa ada seratus kartu
    val src = remember { MutableInteractionSource() }
    val over by src.collectIsHoveredAsState()
    var used by remember { mutableStateOf(false) }
    if (over && !used) SideEffect { used = true }
    hoverable(src).then(if (used || over) Modifier.leaning(shape, strength) else Modifier.clip(shape))
}

private fun Modifier.leaning(shape: Shape, strength: Float) = composed {
    var at by remember { mutableStateOf<Offset?>(null) }      // -1..1 dari tengah kartu
    val soft = spring<Float>(stiffness = 260f)
    val x by animateFloatAsState(at?.x ?: 0f, soft)
    val y by animateFloatAsState(at?.y ?: 0f, soft)
    val on by animateFloatAsState(if (at != null) 1f else 0f, soft)
    this
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent()
                    val p = e.changes.first().position
                    at = if (e.type == PointerEventType.Exit || size.width == 0) null
                    else Offset((p.x / size.width * 2 - 1).coerceIn(-1f, 1f), (p.y / size.height * 2 - 1).coerceIn(-1f, 1f))
                }
            }
        }
        .graphicsLayer {
            rotationY = x * strength; rotationX = -y * strength * .8f
            scaleX = 1f + .035f * on; scaleY = scaleX
            cameraDistance = 14f * density
            shadowElevation = 14.dp.toPx() * on; this.shape = shape; clip = false
        }
        .clip(shape)
        .drawWithContent {
            drawContent()
            if (on > .01f) drawRect(Brush.radialGradient(
                listOf(Color.White.copy(alpha = .24f * on), Color.Transparent), Offset((x + 1) / 2 * size.width, (y + 1) / 2 * size.height), size.maxDimension * .7f,
            ))
        }
}
