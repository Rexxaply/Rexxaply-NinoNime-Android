package com.ninonime.app.ui.screens.leader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.Leader
import com.ninonime.app.data.LeaderBoard
import com.ninonime.app.data.LeaderEntry
import com.ninonime.app.data.LeaderPeriod
import com.ninonime.app.data.Level
import com.ninonime.app.data.Supa
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.common.edgeToEdge
import com.ninonime.app.ui.common.lookOf
import com.ninonime.app.ui.screens.CosmeticAvatar
import com.ninonime.app.ui.screens.MemberRow
import com.ninonime.app.ui.screens.PageFrameFixed
import com.ninonime.app.ui.theme.Nn

/** Lebar isi di tablet potret: podium, daftar, dan peringkat sendiri tidak melebar berlebihan. */
private val LIST_MAX = 640.dp

/**
 * Halaman penuh "Level & Rank", 50 besar. HP dan tablet potret: satu kolom (periode, podium, daftar).
 * Tablet landscape: podium diam di kiri, periode dan daftar digulir di kanan. Peringkat sendiri ([MineBar]) menempel di bawah daftarnya.
 */
@Composable
fun LeaderScreen(onBack: () -> Unit) {
    val open = LocalOpenTab.current
    var period by remember { mutableStateOf(Leader.openPeriod) }
    LaunchedEffect(period) { Leader.load(period) }
    val board = Leader.boards[period]
    val uid = Supa.session?.userId.orEmpty()
    val worn by rememberWorn(remember(board, uid) { (board?.items.orEmpty().map { it.uid } + uid).filter { it.isNotEmpty() }.distinct() })
    val profile: (String) -> Unit = { open("profile/$it") }
    val cfg = LocalConfiguration.current
    val rest = board?.items.orEmpty().drop(3)
    if (cfg.screenWidthDp >= 840 && cfg.screenWidthDp > cfg.screenHeightDp) PageFrameFixed("Level & Rank", onBack, scroll = false, gap = 0.dp) {
        val end = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 20.dp
        // cahayanya sampai tepi layar seperti di HP; lampu dan permatanya di kolom podium
        Row(Modifier.fillMaxSize().edgeToEdge(20.dp).background(STAGE_GLOW).padding(end = 20.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight().lamp().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = end), verticalArrangement = Arrangement.Center) {
                Top(board, worn, if (cfg.screenWidthDp >= 980) PodiumSize.Wide else PodiumSize.Phone, profile)
            }
            Column(Modifier.weight(1f).fillMaxHeight().padding(top = 14.dp)) {
                Periods(period, Modifier.fillMaxWidth()) { period = it }
                LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(top = 6.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows(rest, period, worn, Dp.Infinity, profile)
                }
                MineBar(board, worn?.get(uid), worn == null, Dp.Infinity, profile)
            }
        }
    } else PageFrameFixed("Level & Rank", onBack, scroll = false, gap = 0.dp) {
        Column(Modifier.fillMaxSize()) {
            // tablet potret: isi dibatasi [LIST_MAX] dan diletakkan di tengah
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item(key = "atas") {
                    // cahaya dari atas halaman sampai tepi layar, melebur sebelum daftarnya
                    Column(Modifier.edgeToEdge(20.dp).background(STAGE_GLOW).lamp().padding(top = 14.dp, bottom = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
                        Periods(period, Modifier.zIndex(1f).fillMaxWidth(), 20.dp) { period = it }
                        Box(Modifier.widthIn(max = LIST_MAX).fillMaxWidth().padding(horizontal = 14.dp)) {
                            Top(board, worn, if (cfg.screenWidthDp >= 600) PodiumSize.Wide else PodiumSize.Phone, profile)
                        }
                    }
                }
                rows(rest, period, worn, LIST_MAX, profile)
            }
            MineBar(board, worn?.get(uid), worn == null, LIST_MAX, profile, Modifier.edgeToEdge(20.dp), PaddingValues(horizontal = 20.dp))
        }
    }
}

/** Judul dan baris peringkat 4 ke bawah. */
private fun LazyListScope.rows(rest: List<LeaderEntry>, period: LeaderPeriod, worn: Map<String, Equipped>?, max: Dp, onOpen: (String) -> Unit) {
    if (rest.isNotEmpty()) item(key = "judul") { Box(Modifier.widthIn(max = max).fillMaxWidth()) { RestTitle(period) } }
    items(rest, key = { it.uid }) { e -> Box(Modifier.widthIn(max = max)) { LeaderRow(e, worn?.get(e.uid), worn == null) { onOpen(e.uid) } } }
}

/** Podium, atau kerangka saat memuat, atau keterangan kosong. */
@Composable
private fun Top(board: LeaderBoard?, worn: Map<String, Equipped>?, size: PodiumSize, onOpen: (String) -> Unit) = when {
    board != null && board.items.isNotEmpty() -> BigThree(board.items.take(3), worn, size, onOpen, Modifier.fillMaxWidth())
    board == null && !Leader.failed -> {
        val sh = leaderShimmer()
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth().height(250.dp).clip(RoundedCornerShape(26.dp)).background(sh))
            repeat(3) { Box(Modifier.fillMaxWidth().height(66.dp).clip(RoundedCornerShape(18.dp)).background(sh)) }
        }
    }
    else -> Text(
        if (board == null) "Peringkat belum bisa dimuat. Keluar dari halaman ini, lalu buka lagi." else "Belum ada peringkat di periode ini.", color = Nn.Mu, fontSize = 13.sp,
        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp), textAlign = TextAlign.Center,
    )
}

/** Pilihan periode. Yang aktif selalu digulir sampai terlihat. [edge] = jarak chip pertama dan terakhir dari tepi. */
@Composable
private fun Periods(now: LeaderPeriod, modifier: Modifier, edge: Dp = 0.dp, onPick: (LeaderPeriod) -> Unit) {
    val row = rememberLazyListState(now.ordinal)
    LaunchedEffect(now) { row.animateScrollToItem((now.ordinal - 1).coerceAtLeast(0)) }
    LazyRow(modifier, row, PaddingValues(horizontal = edge), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(LeaderPeriod.entries) { p ->
            val on = p == now
            Text(
                p.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color(0xFF0B1018) else Nn.Soft, maxLines = 1, softWrap = false,
                modifier = Modifier.clip(CircleShape).background(if (on) Nn.Gold else Nn.S1).border(1.dp, if (on) Nn.Gold else Nn.Line, CircleShape)
                    .clickable { onPick(p) }.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

/** Kepala daftar: isi daftarnya di kiri, periode EXP-nya di kanan. */
@Composable
private fun RestTitle(period: LeaderPeriod) = Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    Text("Peringkat 4 ke bawah", color = Nn.Tx, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
    Text("EXP ${period.tag.lowercase()}", color = Nn.Mu, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun LeaderRow(e: LeaderEntry, eq: Equipped?, hold: Boolean, onClick: () -> Unit) {
    val lvi = remember(e.total, e.role) { Level.of(e.total, e.role) }
    MemberRow("${e.rank}", e.name, e.verified, lvi, e.exp, eq?.nameplate, Modifier.tap(onClick), mine = isMe(e.uid), look = lookOf("user", e.uid, isMe(e.uid))) {
        CosmeticAvatar(e.name, e.avatar, e.frame, e.total, e.role, eq?.frame, 42.dp, animated = true, hold = hold)
    }
}
