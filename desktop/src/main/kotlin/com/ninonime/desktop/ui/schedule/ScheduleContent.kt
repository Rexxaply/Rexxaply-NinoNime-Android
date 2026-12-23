package com.ninonime.desktop.ui.schedule

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.DAYS_ID
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Notice
import com.ninonime.desktop.ui.common.Pill

data class ScheduleData(val day: Int, val kind: String, val week: Map<Int, List<Slot>?>, val now: Long, val failed: Boolean)

/** Pilihan hari di atas, lalu lini masa hari itu; berganti hari menggeser isinya ke arah harinya. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleContent(d: ScheduleData, onDay: (Int) -> Unit, onKind: (String) -> Unit, onOpen: (Anime) -> Unit, onRetry: () -> Unit) {
    val m = LocalMetrics.current
    val ease = CubicBezierEasing(.2f, .8f, .2f, 1f)
    Column(Modifier.fillMaxSize()) {
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp, vertical = 10.dp), Arrangement.SpaceBetween, Arrangement.spacedBy(8.dp)) {
            Text("Jadwal tayang", fontSize = (m.h2 + 6).sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for ((v, label) in listOf("all" to "Semua", "anime" to "Anime", "donghua" to "Donghua")) Pill(label, d.kind == v, Nn.Gold) { onKind(v) } }
        }
        DayBar(d.day, d.week, onDay)
        AnimatedContent(d.day, Modifier.fillMaxSize(), transitionSpec = {
            val way = if (WEEK.indexOf(targetState) > WEEK.indexOf(initialState)) 1 else -1
            (fadeIn(tween(260, 60)) + slideInHorizontally(tween(440, easing = ease)) { way * it / 10 }) togetherWith (fadeOut(tween(130)) + slideOutHorizontally(tween(220)) { -way * it / 16 })
        }) { day ->
            val slots = d.week[day]
            when {
                slots == null && d.failed -> Notice("Jadwal belum bisa dimuat", "Periksa koneksi internetmu, lalu coba lagi.", icon = "refresh", action = "Coba lagi", onAction = onRetry)
                slots == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), Nn.Red, 3.dp) }
                slots.isEmpty() -> Notice("Tidak ada yang tayang hari ${DAYS_ID[day]}", "Coba hari lain di atas.", icon = "schedule")
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = m.pad.dp, end = m.pad.dp, top = 14.dp, bottom = 40.dp)) {
                    items(slots.size, { slots[it].time ?: "nanti" }) { SlotRow(slots[it], d.now, last = it == slots.lastIndex, onOpen) }
                }
            }
        }
    }
}
