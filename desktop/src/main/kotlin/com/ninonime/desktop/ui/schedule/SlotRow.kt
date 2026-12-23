package com.ninonime.desktop.ui.schedule

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn

private enum class Phase { DONE, NOW, NEXT, UNKNOWN }

/** Satu jam di lini masa: jamnya di kiri, titik di garis (berdenyut hijau saat sedang tayang), judul-judulnya di kanan. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SlotRow(slot: Slot, now: Long, last: Boolean, onOpen: (Anime) -> Unit) {
    val m = LocalMetrics.current
    val at = slot.items.first().airTimestampUtc?.takeIf { slot.time != null }
    val phase = when { at == null -> Phase.UNKNOWN; slot.items.first().onAir(now) -> Phase.NOW; at > now -> Phase.NEXT; else -> Phase.DONE }
    val pulse by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1300), RepeatMode.Restart))
    val side = if (m.compact) 76f else 112f
    Row(Modifier.drawBehind {
        val x = (side - 16).dp.toPx(); val y = 22.dp.toPx(); val r = 6.dp.toPx()
        drawLine(Nn.Line, Offset(x, y), Offset(x, if (last) size.height - 20.dp.toPx() else size.height + y), 2.dp.toPx())
        if (phase == Phase.NOW) drawCircle(Nn.Ok.copy(alpha = .5f * (1 - pulse)), r + 14.dp.toPx() * pulse, Offset(x, y))
        drawCircle(Nn.Bg, r + 3.dp.toPx(), Offset(x, y))
        drawCircle(when (phase) { Phase.NOW -> Nn.Ok; Phase.DONE -> Nn.Mu; Phase.NEXT -> Nn.Gold; Phase.UNKNOWN -> Nn.Line }, r, Offset(x, y))
    }.padding(bottom = 18.dp)) {
        Column(Modifier.width((side - 32).dp).padding(top = 10.dp)) {
            Text(slot.time ?: "Belum pasti", fontSize = if (slot.time == null) 13.sp else if (m.compact) 16.sp else 20.sp, fontWeight = FontWeight.Bold, color = if (phase == Phase.DONE || phase == Phase.UNKNOWN) Nn.Mu else Nn.Tx)
            val note = when (phase) { Phase.NOW -> "sedang tayang"; Phase.NEXT -> countdown(at!! - now); else -> null }
            if (note != null) Text(note, fontSize = 12.sp, lineHeight = 15.sp, color = if (phase == Phase.NOW) Nn.Ok else Nn.Gold)
        }
        Box(Modifier.width(32.dp))
        val room = m.content - 2 * m.pad - side
        val want = m.tiles.width.coerceAtMost(330f); val n = maxOf(1, ((room + m.gap) / (want + m.gap)).toInt()); val w = (room - m.gap * (n - 1)) / n - .5f
        FlowRow(horizontalArrangement = Arrangement.spacedBy(m.gap.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            slot.items.forEach { i -> Box(Modifier.width(w.dp)) { AirTile(i, phase == Phase.DONE) { onOpen(i.anime) } } }
        }
    }
}

/** "3 jam lagi", "25 menit lagi", "2 hari lagi". */
internal fun countdown(ms: Long): String {
    val min = ms / 60_000
    return when { min < 1 -> "sebentar lagi"; min < 60 -> "$min menit lagi"; min < 48 * 60 -> "${min / 60} jam lagi"; else -> "${min / 1440} hari lagi" }
}
