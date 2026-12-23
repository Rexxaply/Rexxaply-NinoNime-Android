package com.ninonime.desktop.ui.account

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.account.ProfileColors
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Field
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Pilihan warna: auto (mengikuti banner atau foto), sepuluh warna siap pakai, atau kode sendiri. null = auto. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColorLine(label: String, now: String?, onPick: (String?) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
    var code by remember(now) { mutableStateOf(now?.takeIf { it !in ProfileColors.PRESETS }.orEmpty()) }
    Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nn.Soft)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Dot(null, now == null) { onPick(null) }
        ProfileColors.PRESETS.forEach { hex -> Dot(hex, now.equals(hex, true)) { onPick(hex) } }
        Field("", code, { t ->
            code = "#" + t.uppercase().filter { it in "0123456789ABCDEF" }.take(6)
            if (code == "#") code = ""
            if (ProfileColors.parse(code) != null) onPick(code)
        }, Modifier.width(118.dp), placeholder = "#7C3AED")
    }
}

@Composable
private fun Dot(hex: String?, on: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val grow by animateFloatAsState(if (on) 1.12f else if (src.hovered()) 1.07f else 1f, spring(dampingRatio = .45f, stiffness = 500f))
    Box(Modifier.height(50.dp), Alignment.Center) { Box(
        Modifier.size(36.dp).graphicsLayer { scaleX = grow; scaleY = grow }.semantics { contentDescription = hex ?: "Auto"; selected = on }.press(src, CircleShape, onClick = onClick)
            .background(hex?.let(ProfileColors::parse) ?: Nn.S2).border(if (on) 3.dp else 1.dp, if (on) Color.White else Color.White.copy(alpha = .16f), CircleShape), Alignment.Center,
    ) { if (hex == null) Text("Auto", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Nn.Soft) } }
}
