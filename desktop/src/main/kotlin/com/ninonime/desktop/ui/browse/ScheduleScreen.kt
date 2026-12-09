package com.ninonime.desktop.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.data.LocalRepository
import com.ninonime.desktop.data.ScheduleDay
import com.ninonime.desktop.data.ScheduleEntry
import com.ninonime.desktop.nav.AppState
import com.ninonime.desktop.theme.NinoColors
import com.ninonime.desktop.ui.common.LoadView
import com.ninonime.desktop.ui.common.PosterArt
import com.ninonime.desktop.ui.common.SectionTitle
import com.ninonime.desktop.ui.common.rememberLoad

@Composable
fun ScheduleScreen(state: AppState) {
    val repo = LocalRepository.current
    val load by rememberLoad { repo.schedule() }
    Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp)) {
        SectionTitle("Jadwal Tayang", Modifier.padding(bottom = 14.dp))
        LoadView(load, "Jadwal belum tersedia", isEmpty = { d -> d.all { it.entries.isEmpty() } }) { days ->
            LazyRow(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(days, key = { it.day }) { DayColumn(it, state) }
            }
        }
    }
}

@Composable
private fun DayColumn(day: ScheduleDay, state: AppState) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.width(250.dp).fillMaxHeight().clip(shape).background(NinoColors.Surface)
            .border(1.dp, if (day.isToday) NinoColors.Accent else NinoColors.Outline, shape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(day.day + if (day.isToday) " • Hari ini" else "", color = if (day.isToday) NinoColors.Accent else NinoColors.TextPrimary, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) { items(day.entries, key = { it.title.id }) { EntryRow(it) { state.open(it.title.id) } } }
    }
}

@Composable
private fun EntryRow(e: ScheduleEntry, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(NinoColors.SurfaceHigh).clickable(onClick = onClick).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PosterArt(e.title, Modifier.width(40.dp).height(56.dp).clip(RoundedCornerShape(6.dp)), initialsSize = 14.sp)
        Column(Modifier.weight(1f)) {
            Text(e.title.name, color = NinoColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            Text("${e.time} WIB • ${e.title.category.label}", color = NinoColors.TextMuted, style = MaterialTheme.typography.labelSmall)
        }
    }
}
