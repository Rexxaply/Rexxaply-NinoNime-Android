package com.ninonime.desktop.ui.common

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.theme.Nn

/** Bisa diklik dengan tetikus maupun papan ketik: kursor tangan, dan garis emas saat dipilih lewat Tab. */
fun Modifier.press(source: MutableInteractionSource, shape: Shape, enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit) = composed {
    val focused by source.collectIsFocusedAsState()
    this
        .border(2.dp, if (focused) Nn.Gold else Color.Transparent, shape)
        .clip(shape)
        .hoverable(source)
        .clickable(source, null, enabled, role = role, onClick = onClick)
        .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
}

@Composable
fun MutableInteractionSource.hovered(): Boolean { val h by collectIsHoveredAsState(); return h }
