package com.ninonime.desktop.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn

/** Judul seksi polos, dengan isi di sisi kanannya. */
@Composable
fun SectionHead(title: String, end: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().heightIn(min = 44.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
) {
    Text(title, fontSize = LocalMetrics.current.h2.sp, fontWeight = FontWeight.Bold)
    end()
}

/** Judul seksi Beranda: ikon berwarna milik seksi itu, dan "Lihat semua" yang panahnya maju saat disorot. */
@Composable
fun SectionTitle(title: String, icon: String, accent: Color, onAll: (() -> Unit)? = null) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    Row(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp).heightIn(min = 44.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Row(Modifier.weight(1f, fill = false), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Box(Modifier.size((m.h2 * 1.55f).dp).background(accent.copy(alpha = .16f), RoundedCornerShape((m.h2 * .5f).dp)), Alignment.Center) { Ic(icon, size = (m.h2 * .85f).dp, tint = accent) }
            Text(title, fontSize = m.h2.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onAll != null) {
            val over = src.hovered()
            val move by animateFloatAsState(if (over) 1f else 0f)
            Row(Modifier.height(40.dp).press(src, RoundedCornerShape(12.dp), onClick = onAll).padding(start = 12.dp, end = 10.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                Text("Lihat semua", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (over) Nn.Tx else Nn.Mu, maxLines = 1)
                Box(Modifier.graphicsLayer { translationX = 4.dp.toPx() * move }) { Ic("chev", size = 16.dp, tint = if (over) accent else Nn.Mu) }
            }
        }
    }
}
