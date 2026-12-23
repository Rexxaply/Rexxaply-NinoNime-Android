package com.ninonime.desktop.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.theme.Nn

/** Tab bersama satu penanda merah yang meluncur. */
@Composable
fun SlideTabs(labels: List<String>, at: Int, modifier: Modifier = Modifier, size: Float = 14.5f, onPick: (Int) -> Unit) {
    val x = animateFloatAsState(at.toFloat(), spring(dampingRatio = .78f, stiffness = 420f))
    Row(modifier.height(46.dp).background(Nn.S1, RoundedCornerShape(23.dp)).border(1.dp, Nn.Line, RoundedCornerShape(23.dp)).padding(4.dp).drawBehind {
        val w = this.size.width / labels.size; val h = this.size.height
        drawRoundRect(Nn.Red, Offset(w * x.value, 0f), Size(w, h), CornerRadius(h / 2))
    }) {
        labels.forEachIndexed { i, t ->
            val src = remember { MutableInteractionSource() }
            val color by animateColorAsState(if (i == at) Color.White else if (src.hovered()) Nn.Tx else Nn.Mu)
            Box(Modifier.weight(1f).fillMaxHeight().semantics { selected = i == at }.press(src, RoundedCornerShape(19.dp), role = Role.Tab) { onPick(i) }, Alignment.Center) {
                Text(t, fontSize = size.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
            }
        }
    }
}
