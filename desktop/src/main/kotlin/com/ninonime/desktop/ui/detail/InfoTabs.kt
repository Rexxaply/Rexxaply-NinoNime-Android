package com.ninonime.desktop.ui.detail

import com.ninonime.app.ui.common.LocalPageTone
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.grabX
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Baris tab yang menempel di atas saat digulir. Garis merahnya tumbuh di bawah tab yang dipilih. */
@Composable
internal fun InfoTabs(tabs: List<InfoTab>, now: InfoTab, onPick: (InfoTab) -> Unit) {
    val m = LocalMetrics.current
    // tab yang dipilih selalu terlihat utuh, dengan sedikit tetangganya supaya jelas barisnya masih bersambung
    val bar = rememberScrollState()
    val spots = remember { mutableStateMapOf<InfoTab, Pair<Int, Int>>() }
    val room = with(LocalDensity.current) { 34.dp.roundToPx() }
    val inset = with(LocalDensity.current) { (m.pad - 12).coerceAtLeast(0f).dp.roundToPx() }
    LaunchedEffect(now, spots[now], bar.viewportSize, bar.maxValue) {
        val (from, to) = spots[now]?.let { it.first + inset - room to it.second + inset + room } ?: return@LaunchedEffect
        val goal = if (to > bar.value + bar.viewportSize) to - bar.viewportSize else if (from < bar.value) from else return@LaunchedEffect
        bar.animateScrollTo(goal.coerceIn(0, bar.maxValue))
    }
    val tone = LocalPageTone.current
    Column(Modifier.fillMaxWidth().background(tone.back)) {
        Row(Modifier.fillMaxWidth().grabX(bar, onMove = { bar.dispatchRawDelta(-it) }) {}.horizontalScroll(bar).padding(horizontal = (m.pad - 12).coerceAtLeast(0f).dp), Arrangement.spacedBy(4.dp)) {
            tabs.forEach { t ->
                val src = remember { MutableInteractionSource() }
                val on = t == now
                val grow by animateFloatAsState(if (on) 1f else 0f)
                Box(
                    Modifier.onPlaced { spots[t] = it.positionInParent().x.toInt().let { x -> x to x + it.size.width } }.height(50.dp).semantics { selected = on }.press(src, RoundedCornerShape(10.dp), role = Role.Tab) { onPick(t) }.padding(horizontal = 12.dp).drawBehind {
                        val w = size.width * grow; val h = 3.dp.toPx()
                        drawRoundRect(tone.mark, Offset((size.width - w) / 2, size.height - h), Size(w, h), CornerRadius(h / 2))
                    },
                    Alignment.Center,
                ) { Text(t.label, fontSize = (m.small + 1.5f).sp, fontWeight = FontWeight.Bold, color = if (on) Nn.Tx else if (src.hovered()) Nn.Soft else Nn.Mu, maxLines = 1) }
            }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp).height(1.dp).background(Nn.Line))
    }
}
