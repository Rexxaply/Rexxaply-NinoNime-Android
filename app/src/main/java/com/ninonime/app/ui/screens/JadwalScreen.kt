package com.ninonime.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeApi
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.DAYS_ID
import com.ninonime.app.data.AIR_WINDOW_MS
import com.ninonime.app.data.ScheduleItem
import com.ninonime.app.data.episodeSummary
import com.ninonime.app.data.wibNow
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.ScoreBadge
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.coverKey
import com.ninonime.app.ui.common.rememberCardDecor
import com.ninonime.app.ui.common.sharedCover
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZoneOffset

/** Hari ditampilkan Senin → Minggu; angkanya sama dengan WibNow.day / Slot.day (Minggu = 0). */
private val ORDER = listOf(1, 2, 3, 4, 5, 6, 0)
private val SHORT = listOf("Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab")

/** Ingatan layar Jadwal (hari terpilih, hasil per hari, posisi gulir) supaya pindah tab lalu kembali tidak memuat ulang. */
internal object ScheduleStore {
    var day by mutableIntStateOf(-1)                                   // -1 = ikut hari ini
    val cache = mutableStateMapOf<Int, List<ScheduleItem>>()
    val autoDone = HashSet<Int>()
    var index = 0
    var offset = 0
}

/** Tanggal (hari dalam bulan, WIB) tiap hari pada minggu berjalan Senin–Minggu. */
private fun weekDates(): Map<Int, Int> {
    val t = LocalDate.now(ZoneOffset.ofHours(7))
    val mon = t.minusDays((t.dayOfWeek.value - 1).toLong())
    return ORDER.mapIndexed { i, d -> d to mon.plusDays(i.toLong()).dayOfMonth }.toMap()
}

/**
 * Jadwal tayang satu minggu: Anime + Donghua digabung per hari (jam tayang opsional: berjam urut dari paling awal, tanpa jam di bagian bawah). Bilah hari menempel di atas saat digulir.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun JadwalScreen() {
    var now by remember { mutableStateOf(wibNow()) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = wibNow(); nowMs = System.currentTimeMillis() } }      // SEKARANG & hari ini ikut berganti
    val today = now.day
    val sel = if (ScheduleStore.day in 0..6) ScheduleStore.day else today
    val dates = remember(today) { weekDates() }
    val data = ScheduleStore.cache[sel]
    var failed by remember(sel) { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(sel, reload) {
        if (ScheduleStore.cache[sel] == null) {
            failed = false
            runCatching { AnimeApi.scheduleAll(sel) }.onSuccess { ScheduleStore.cache[sel] = it }.onFailure { failed = true }
        }
    }
    val list = rememberLazyListState(ScheduleStore.index, ScheduleStore.offset)
    LaunchedEffect(list) {
        androidx.compose.runtime.snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }
            .collect { ScheduleStore.index = it.first; ScheduleStore.offset = it.second }
    }
    // pertama kali hari ini terbuka: gulir ke tayangan berjam yang sedang / berikutnya
    LaunchedEffect(sel, data) {
        if (data != null && sel == today && ScheduleStore.autoDone.add(sel)) {
            val i = data.indexOfFirst { it.timed && (it.onAir(nowMs) || (it.airTimestampUtc ?: 0L) > nowMs) }
            if (i > 1) list.scrollToItem(i + 1)
        }
    }
    val open = LocalOpenAnime.current
    LazyColumn(state = list, modifier = Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 130.dp)) {
        item(key = "head") {
            Column(Modifier.padding(horizontal = 20.dp).padding(top = 18.dp, bottom = 14.dp)) {
                Text("Jadwal", style = MaterialTheme.typography.headlineSmall.copy(fontSize = 28.sp, lineHeight = 32.sp))
                Text("Anime & Donghua · jam dalam WIB", style = MaterialTheme.typography.bodySmall, color = Nn.Mu)
            }
        }
        stickyHeader(key = "days") {
            Row(
                Modifier.fillMaxWidth().background(Nn.Bg).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (d in ORDER) DayChip(SHORT[d], dates[d] ?: 0, on = d == sel, isToday = d == today, Modifier.weight(1f)) { ScheduleStore.day = d }
            }
        }
        when {
            failed -> item(key = "err") {
                Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Jadwal belum bisa dimuat.", color = Nn.RedT, fontSize = 13.sp, textAlign = TextAlign.Center)
                    NnButton("Coba lagi", { failed = false; reload++ }, primary = false)
                }
            }
            data == null -> item(key = "load") {
                Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp))
                }
            }
            data.isEmpty() -> item(key = "empty") {
                Text(
                    "Belum ada tayangan di hari ${DAYS_ID[sel]}.", color = Nn.Mu, fontSize = 13.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 50.dp, start = 24.dp, end = 24.dp),
                )
            }
            else -> {
                item(key = "count") {
                    Text(
                        "${DAYS_ID[sel]} · ${data.size} tayangan" + if (sel == today) " · hari ini" else "",
                        fontSize = 12.sp, color = Nn.Mu, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
                val firstUntimed = data.indexOfFirst { !it.timed }
                itemsIndexed(data, key = { _, it -> it.anime.id }) { i, it ->
                    if (i == firstUntimed && i > 0) Text(
                        "Jam tayang belum diumumkan", fontSize = 11.5.sp, color = Nn.Mu, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp),
                    )
                    JadwalRow(it, onAir = it.onAir(nowMs), past = it.airTimestampUtc?.let { t -> sel == today && nowMs >= t + AIR_WINDOW_MS } == true, today = sel == today) { open(it.anime, "jad") }
                }
            }
        }
    }
}

@Composable
private fun DayChip(label: String, date: Int, on: Boolean, isToday: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier.clip(shape).background(if (on) Nn.Red else Nn.S1).border(1.dp, if (on) Nn.Red else if (isToday) Nn.Gold.copy(alpha = .6f) else Nn.Line, shape)
            .clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else if (isToday) Nn.Gold else Nn.Mu, maxLines = 1)
        Text(date.toString(), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = if (on) Color.White else Nn.Tx, maxLines = 1)
    }
}

@Composable
private fun JadwalRow(item: ScheduleItem, onAir: Boolean, past: Boolean, today: Boolean, onClick: () -> Unit) {
    val a = item.anime
    val shape = RoundedCornerShape(22.dp)
    val decor = rememberCardDecor(coverKey(a.id, "jad"))
    val ep = remember(a.id) { episodeSummary(a)?.rows?.firstOrNull()?.n }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // kolom jam: berjam → HH:mm WIB; tanpa jam → "TBA" redup (tata letak tetap sama)
        Column(Modifier.width(46.dp).padding(top = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (item.airTimeWib != null) {
                Text(item.airTimeWib, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = if (onAir) Nn.Gold else if (past) Nn.Mu else Nn.Tx, maxLines = 1, softWrap = false)
                Text("WIB", fontSize = 9.sp, color = Nn.Mu, fontWeight = FontWeight.SemiBold)
            } else Text("TBA", fontSize = 12.sp, color = Nn.Mu, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Row(
            Modifier.weight(1f).clip(shape).background(Nn.S1).border(1.dp, if (onAir) Nn.Red.copy(alpha = .8f) else Nn.Line, shape)
                .clickable(onClick = onClick).padding(9.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.width(70.dp).sharedCover(coverKey(a.id, "jad")).aspectRatio(2f / 2.85f).clip(RoundedCornerShape(14.dp)).background(Nn.S2)) {
                CoverImage(a.cover, a.title, Modifier.fillMaxSize())
                ScoreBadge(a.score, Modifier.align(Alignment.TopEnd).padding(4.dp).graphicsLayer { alpha = decor.value })
            }
            Column(
                Modifier.weight(1f).align(Alignment.CenterVertically).graphicsLayer { alpha = (0.35f + 0.65f * decor.value) * (if (past) 0.75f else 1f) },
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    CatBadge(a.category)
                    ep?.let { Text("Episode $it", fontSize = 11.5.sp, color = Nn.Gold, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                }
                Text(a.title, fontSize = 15.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val meta = listOfNotNull(a.studios.firstOrNull(), a.type.takeIf { it.isNotEmpty() }, a.eps?.let { "$it Eps" })
                if (meta.isNotEmpty()) Text(meta.joinToString("  •  "), fontSize = 12.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
                when {
                    onAir -> NowPill()
                    past -> Text("Sudah tayang", fontSize = 11.sp, color = Nn.Mu)
                    item.airTimeWib == null && today -> Text("Update hari ini", fontSize = 11.sp, color = Nn.Soft, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Penanda kategori kecil: Anime (merah) / Donghua (emas, sama dengan badge di Beranda). */
@Composable
internal fun CatBadge(c: ContentCategory) {
    if (c == ContentCategory.DONGHUA) DonghuaTag(9.5f)
    else Text(
        "Anime", fontSize = 9.5.sp, lineHeight = 11.4.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1, softWrap = false,
        modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(Nn.Red).padding(horizontal = 5.dp, vertical = 1.5.dp),
    )
}

@Composable
private fun NowPill() {
    Row(
        Modifier.clip(CircleShape).background(Nn.Red.copy(alpha = .18f)).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(Nn.Red))
        Text("SEKARANG", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Nn.RedT, maxLines = 1, softWrap = false)
    }
}
