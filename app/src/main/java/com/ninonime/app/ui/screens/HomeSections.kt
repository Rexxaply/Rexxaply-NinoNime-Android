package com.ninonime.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeApi
import com.ninonime.app.data.DAYS_ID
import com.ninonime.app.data.MONTHS_ID
import com.ninonime.app.data.Slot
import com.ninonime.app.data.hhmm
import com.ninonime.app.data.wibNow
import com.ninonime.app.ui.common.AnimeCard
import com.ninonime.app.ui.common.Cover
import com.ninonime.app.ui.common.ScoreBadge
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
private fun SecTitle(t: String, sub: String? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 12.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(t, style = MaterialTheme.typography.titleLarge)
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Nn.Mu)
    }
}

@Composable
private fun Skeleton(h: Int) = Box(Modifier.fillMaxWidth().height(h.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S1))

/** Isi Beranda: Tayang hari ini, 10 Hot Anime, Musim ini. (Terakhir Ditonton muncul setelah pemutar siap.) */
@Composable
fun HomeSections() {
    TodaySection()
    HotSection()
    SeasonSection()
}

// ---------------- Tayang hari ini ----------------
@Composable
private fun TodaySection() {
    val now = remember { wibNow() }
    var items by remember { mutableStateOf<List<Pair<Anime, Slot>>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { AnimeApi.scheduleFor(now.day) }.onSuccess { items = it }.onFailure { failed = true } }
    SecTitle("Tayang hari ini", "${DAYS_ID[now.day]}, ${now.dayOfMonth} ${MONTHS_ID[now.month]} · WIB")
    val l = items
    when {
        failed -> Text("Jadwal belum bisa dimuat.", color = Nn.Mu, style = MaterialTheme.typography.bodySmall)
        l == null -> Skeleton(190)
        l.isEmpty() -> Text("Belum ada anime yang tayang hari ini.", color = Nn.Mu, style = MaterialTheme.typography.bodySmall)
        else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(end = 8.dp)) {
            items(l, key = { it.first.id }) { (a, s) ->
                val past = s.min < now.min - 30
                Column(Modifier.width(104.dp).alpha(if (past) .55f else 1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Cover(a.cover, a.title, Modifier.width(104.dp).height(140.dp)) { ScoreBadge(a.score, Modifier.align(Alignment.TopEnd).padding(5.dp)) }
                    Text(hhmm(s.min), color = if (past) Nn.Mu else Nn.Gold, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    Text(a.title, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, color = Nn.Tx), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// ---------------- 10 Hot Anime ----------------
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HotSection() {
    var items by remember { mutableStateOf<List<Anime>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { AnimeApi.hot() }.onSuccess { items = it }.onFailure { failed = true } }
    SecTitle("10 Hot Anime", "Musim ini")
    val l = items
    if (failed) { Text("Daftar belum bisa dimuat.", color = Nn.Mu, style = MaterialTheme.typography.bodySmall); return }
    if (l == null) { Skeleton(300); return }
    if (l.isEmpty()) return
    val pager = rememberPagerState(initialPage = 0) { l.size }
    // geser otomatis tiap 3,5 detik; berhenti selagi disentuh
    val dragging by pager.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragging, l.size) {
        if (dragging) return@LaunchedEffect
        while (true) { delay(3500); pager.animateScrollToPage((pager.currentPage + 1) % l.size) }
    }
    HorizontalPager(pager, contentPadding = PaddingValues(horizontal = 56.dp), pageSpacing = 14.dp, modifier = Modifier.fillMaxWidth()) { i ->
        val a = l[i]
        val off = abs(pager.currentPage - i + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
        Column(Modifier.graphicsLayer { val sc = 1f - .1f * off; scaleX = sc; scaleY = sc; alpha = 1f - .4f * off }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Cover(a.cover, a.title, Modifier.fillMaxWidth().height(250.dp)) {
                Text(
                    "#${i + 1}", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = if (i == 0) Color(0xFF1A1200) else Nn.Tx,
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(9.dp)).background(if (i == 0) Nn.Gold else Color(0xCC0B1018)).padding(horizontal = 8.dp, vertical = 3.dp),
                )
                ScoreBadge(a.score, Modifier.align(Alignment.TopEnd).padding(8.dp))
            }
            Text(a.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
            Text(a.genres.take(3).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Nn.Mu, maxLines = 1, modifier = Modifier.padding(horizontal = 4.dp))
        }
    }
}

// ---------------- Musim ini (grid 3 kolom, tombol muat lebih banyak) ----------------
@Composable
private fun SeasonSection() {
    val list = remember { mutableStateListOf<Anime>() }
    var page by remember { mutableStateOf(1) }
    var more by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var kick by remember { mutableStateOf(0) }
    LaunchedEffect(kick) {
        if (loading || !more) return@LaunchedEffect
        loading = true; failed = false
        runCatching { AnimeApi.now(page) }
            .onSuccess { r -> r.items.forEach { n -> if (list.none { it.id == n.id }) list.add(n) }; more = r.next; page++ }
            .onFailure { failed = true }
        loading = false
    }
    SecTitle("Musim ini")
    val rows = list.chunked(3)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { AnimeCard(it, Modifier.weight(1f)) }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    when {
        loading && list.isEmpty() -> Skeleton(260)
        !loading && more && !failed && list.isNotEmpty() -> Text(
            "Muat lebih banyak", color = Nn.Gold, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth().padding(top = 18.dp).clip(RoundedCornerShape(12.dp)).background(Nn.S1).clickable { kick++ }.padding(14.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        loading -> Text("Memuat…", color = Nn.Mu, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 14.dp))
        failed -> Text("Gagal memuat. Ketuk untuk coba lagi.", color = Nn.RedT, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 14.dp).clickable { failed = false; kick++ })
    }
}
