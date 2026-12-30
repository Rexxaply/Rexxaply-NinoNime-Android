package com.ninonime.app.ui.screens.leader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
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
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.Leader
import com.ninonime.app.data.LeaderBoard
import com.ninonime.app.data.LeaderEntry
import com.ninonime.app.data.LeaderPeriod
import com.ninonime.app.data.Level
import com.ninonime.app.data.Supa
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.common.edgeToEdge
import com.ninonime.app.ui.screens.CosmeticAvatar
import com.ninonime.app.ui.screens.MemberRow
import com.ninonime.app.ui.screens.PageFrameFixed
import com.ninonime.app.ui.theme.Nn

/** Lebar isi di tablet potret: podium, daftar, dan peringkat sendiri tidak melebar berlebihan. */
private val LIST_MAX = 640.dp

/**
 * Halaman penuh "Level & Rank", 50 besar. HP dan tablet potret: satu kolom (ringkasan sendiri, periode, podium, daftar).
 * Tablet landscape: ringkasan dan podium diam di kiri, periode dan daftar digulir di kanan. Peringkat sendiri ([MineBar]) menempel di bawah daftarnya.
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
    val mine = @Composable { MineCard(board, worn?.get(uid), worn == null) }
    val rest = board?.items.orEmpty().drop(3)
    if (cfg.screenWidthDp >= 840 && cfg.screenWidthDp > cfg.screenHeightDp) PageFrameFixed("Level & Rank", onBack, scroll = false) {
        val end = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 20.dp
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = end), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                mine()
                Top(board, period, worn, PodiumSize.Wide, profile)
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Periods(period) { period = it }
                LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(top = 6.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows(rest, worn, Dp.Infinity, profile)
                }
                MineBar(board, worn?.get(uid), worn == null, Dp.Infinity, profile)
            }
        }
    } else PageFrameFixed("Level & Rank", onBack, scroll = false, gap = 0.dp) {
        Column(Modifier.fillMaxSize()) {
            // tablet potret: isi dibatasi [LIST_MAX] dan diletakkan di tengah
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(top = 14.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item(key = "atas") {
                    Column(Modifier.widthIn(max = LIST_MAX).fillMaxWidth().padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        mine()
                        Periods(period) { period = it }
                        Top(board, period, worn, if (cfg.screenWidthDp >= 600) PodiumSize.Wide else PodiumSize.Phone, profile)
                    }
                }
                rows(rest, worn, LIST_MAX, profile)
            }
            MineBar(board, worn?.get(uid), worn == null, LIST_MAX, profile, Modifier.edgeToEdge(20.dp), PaddingValues(horizontal = 20.dp))
        }
    }
}

/** Judul dan baris peringkat 4 ke bawah. */
private fun LazyListScope.rows(rest: List<LeaderEntry>, worn: Map<String, Equipped>?, max: Dp, onOpen: (String) -> Unit) {
    if (rest.isNotEmpty()) item(key = "judul") { Box(Modifier.widthIn(max = max).fillMaxWidth()) { RestTitle() } }
    items(rest, key = { it.uid }) { e -> Box(Modifier.widthIn(max = max)) { LeaderRow(e, worn?.get(e.uid), worn == null) { onOpen(e.uid) } } }
}

/** Podium, atau kerangka saat memuat, atau keterangan kosong. */
@Composable
private fun Top(board: LeaderBoard?, period: LeaderPeriod, worn: Map<String, Equipped>?, size: PodiumSize, onOpen: (String) -> Unit) = when {
    board != null && board.items.isNotEmpty() -> BigThree(board.items.take(3), period.label, worn, size, onOpen, Modifier.fillMaxWidth())
    board == null && !Leader.failed -> {
        val sh = leaderShimmer()
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth().height(380.dp).clip(RoundedCornerShape(26.dp)).background(sh))
            repeat(3) { Box(Modifier.fillMaxWidth().height(66.dp).clip(RoundedCornerShape(18.dp)).background(sh)) }
        }
    }
    else -> Text(
        if (board == null) "Peringkat belum bisa dimuat. Keluar dari halaman ini, lalu buka lagi." else "Belum ada peringkat di periode ini.", color = Nn.Mu, fontSize = 13.sp,
        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp), textAlign = TextAlign.Center,
    )
}

@Composable
private fun Periods(now: LeaderPeriod, onPick: (LeaderPeriod) -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    for (p in LeaderPeriod.entries) {
        val on = p == now
        Text(
            p.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color(0xFF0B1018) else Nn.Soft, maxLines = 1, softWrap = false,
            modifier = Modifier.clip(CircleShape).background(if (on) Nn.Gold else Nn.S1).border(1.dp, if (on) Nn.Gold else Nn.Line, CircleShape)
                .clickable { onPick(p) }.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun RestTitle() = Text("Peringkat 4 ke bawah", color = Nn.Soft, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp))

@Composable
private fun LeaderRow(e: LeaderEntry, eq: Equipped?, hold: Boolean, onClick: () -> Unit) {
    val lvi = remember(e.total, e.role) { Level.of(e.total, e.role) }
    MemberRow("${e.rank}", e.name, e.verified, lvi, e.exp, eq?.nameplate, Modifier.tap(onClick), mine = isMe(e.uid)) {
        CosmeticAvatar(e.name, e.avatar, e.frame, e.total, e.role, eq?.frame, 40.dp, animated = true, hold = hold)
    }
}
