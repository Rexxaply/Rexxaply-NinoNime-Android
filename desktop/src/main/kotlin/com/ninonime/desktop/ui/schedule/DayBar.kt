package com.ninonime.desktop.ui.schedule

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.DAYS_ID
import com.ninonime.app.data.wibDateOf
import com.ninonime.app.data.wibNow
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Tujuh hari dengan penanda yang meluncur ke hari yang dipilih. */
@Composable
fun DayBar(day: Int, week: Map<Int, List<Slot>?>, onDay: (Int) -> Unit) {
    val m = LocalMetrics.current
    val at by animateFloatAsState(WEEK.indexOf(day).toFloat(), spring(dampingRatio = .74f, stiffness = 300f))
    val today = wibNow().day
    Row(Modifier.padding(horizontal = m.pad.dp).fillMaxWidth().height(if (m.content < ROOMY) 82.dp else 74.dp).background(Nn.S1, RoundedCornerShape(22.dp)).padding(5.dp).drawBehind {
        val w = size.width / 7
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFFF0383F), Color(0xFFB3161D)), Offset(w * at, 0f), Offset(w * (at + 1), size.height)), Offset(w * at, 0f), Size(w, size.height), CornerRadius(18.dp.toPx()))
    }) { WEEK.forEach { d -> Day(d, d == day, d == today, week[d]?.sumOf { it.items.size }) { onDay(d) } } }
}

/** Lebar isi halaman yang cukup untuk menaruh tanggal di samping nama harinya. */
private const val ROOMY = 860f

/** Tanggal ditulis besar dan terpisah dari jumlah judulnya, supaya dua angka itu tidak tertukar. */
@Composable
private fun RowScope.Day(day: Int, on: Boolean, today: Boolean, count: Int?, onClick: () -> Unit) {
    val m = LocalMetrics.current; val roomy = m.content >= ROOMY
    val src = remember { MutableInteractionSource() }
    val color by animateColorAsState(if (on) Color.White else if (src.hovered()) Nn.Tx else Nn.Mu)
    val name = if (roomy) DAYS_ID[day] + if (today && m.content > 1240) ", hari ini" else "" else DAYS_ID[day].take(3)
    val title = @Composable { Text(name, fontSize = if (roomy) 14.5.sp else 12.5.sp, fontWeight = FontWeight.Bold, color = if (today && !on) Nn.Gold else color, maxLines = 1, softWrap = false) }
    val date = @Composable { Text("${wibDateOf(day).dayOfMonth}", fontSize = if (roomy) 28.sp else 19.sp, lineHeight = if (roomy) 32.sp else 22.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else if (today) Nn.Gold else Nn.Tx, maxLines = 1, softWrap = false) }
    val total = @Composable { Text(if (count == null) "" else "$count judul", fontSize = if (roomy) 12.sp else 10.5.sp, color = color.copy(alpha = .82f), maxLines = 1, softWrap = false) }
    val spot = Modifier.weight(1f).fillMaxHeight().semantics { selected = on }.press(src, RoundedCornerShape(18.dp), role = Role.Tab, onClick = onClick)
    if (roomy) Row(spot, Arrangement.spacedBy(11.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { date(); Column(verticalArrangement = Arrangement.spacedBy(1.dp)) { title(); total() } }
    else Column(spot, Arrangement.Center, Alignment.CenterHorizontally) { title(); date(); total() }
}
