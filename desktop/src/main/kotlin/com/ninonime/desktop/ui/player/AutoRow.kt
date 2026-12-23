package com.ninonime.desktop.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.press

/** Sakelar "Lanjut otomatis". */
@Composable
fun AutoRow(on: Boolean, onChange: (Boolean) -> Unit) {
    val src = remember { MutableInteractionSource() }
    val x by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = .7f, stiffness = 500f))
    val track by animateColorAsState(if (on) Nn.Red else Nn.S2)
    Row(
        Modifier.padding(horizontal = 8.dp).fillMaxWidth().semantics { toggleableState = ToggleableState(on) }.press(src, RoundedCornerShape(12.dp), role = Role.Switch) { onChange(!on) }.heightIn(min = 40.dp).padding(horizontal = 8.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically,
    ) {
        Text("Lanjut otomatis", fontSize = 13.5.sp, color = Nn.Soft)
        Box(Modifier.size(42.dp, 24.dp).background(track, CircleShape), Alignment.CenterStart) { Box(Modifier.offset(x = (3 + 18 * x).dp).size(18.dp).background(Color.White, CircleShape)) }
    }
}
