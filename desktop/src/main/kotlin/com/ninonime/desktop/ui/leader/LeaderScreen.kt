package com.ninonime.desktop.ui.leader

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.Leader
import com.ninonime.app.data.LeaderBoard
import com.ninonime.app.data.LeaderEntry
import com.ninonime.app.data.LeaderPeriod
import com.ninonime.app.ui.screens.leader.STAGE_GLOW
import com.ninonime.app.ui.screens.leader.lamp
import com.ninonime.desktop.account.Person
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.account.FxScope
import com.ninonime.desktop.ui.common.BackPill

/** Halaman Top Leaderboard. */
@Composable
internal fun LeaderScreen() {
    val nav = LocalNavigator.current
    var period by rememberSaveable { mutableStateOf(Leader.openPeriod) }
    LaunchedEffect(period) { Leader.loadPage(period) }
    val shown = rememberBoard(period)
    LeaderContent(shown.board, rememberWorn(shown.board), period, { period = it; Leader.openPeriod = it }, shown.waiting, if (shown.waiting) emptyMap() else Leader.moves(period)) { nav.profile = it }
}

/** Jendela selebar ini memuat panggung dan daftar bersebelahan. */
private const val SIDE_BY_SIDE = 1000f

/**
 * Susunannya sama dengan di HP dan tablet. Jendela lebar: tiga besar diam di panggung kiri, periode dan daftarnya digulir di kanan.
 * Jendela sempit: satu kolom. Peringkat sendiri ([MineBar]) selalu menempel di bawah daftarnya.
 */
@Composable
internal fun LeaderContent(board: LeaderBoard?, worn: Map<String, Equipped>, period: LeaderPeriod, onPeriod: (LeaderPeriod) -> Unit, waiting: Boolean = false, moves: Map<String, Int> = emptyMap(), onOpen: (String) -> Unit) = FxScope {
    val m = LocalMetrics.current; val state = rememberLazyListState()
    val glow by animateFloatAsState(if (waiting) .5f else 1f)
    val rest = board?.items.orEmpty().drop(3)
    LaunchedEffect(period) { state.scrollToItem(0) }
    if (m.content >= SIDE_BY_SIDE && m.body >= 540f) Row(Modifier.fillMaxSize().background(STAGE_GLOW).padding(end = m.pad.dp)) {
        val list = ((m.content - 2 * m.pad) * .46f).coerceIn(470f, 720f); val stage = m.content - 3 * m.pad - list
        Box(Modifier.weight(1f).fillMaxHeight().lamp()) {
            Box(Modifier.align(Alignment.Center).padding(horizontal = m.pad.dp).padding(bottom = 24.dp)) { Top(board, worn, waiting, stage, m.body, moves, onOpen) }
            if (LocalNavigator.current.stack.size > 1) BackPill(Modifier.padding(start = m.pad.dp, top = 10.dp))
        }
        Column(Modifier.width(list.dp).fillMaxHeight().padding(top = 8.dp)) {
            Heading()
            Periods(period, list, Modifier.padding(top = 16.dp), onPeriod)
            if (rest.isNotEmpty()) RestTitle(period, moves.isNotEmpty())
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp).graphicsLayer { alpha = glow }) {
                LazyColumn(Modifier.fillMaxSize().padding(end = 14.dp), state, PaddingValues(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { rows(rest, worn, moves, 0f, onOpen) }
                VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
            }
            MineBar(board, worn, 0f, moves, onOpen)
        }
    } else Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                item("judul") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp).padding(top = 10.dp, bottom = 6.dp), Arrangement.spacedBy(14.dp)) {
                        if (LocalNavigator.current.stack.size > 1) BackPill()
                        Heading()
                    }
                }
                item("atas") {
                    // garisnya batas atas panggung, supaya lampunya tidak tampak terpotong
                    Column(Modifier.fillMaxWidth().background(STAGE_GLOW).lamp().drawBehind { drawRect(Nn.Line, size = Size(size.width, 1.dp.toPx())) }.padding(horizontal = m.pad.dp).padding(top = 14.dp, bottom = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
                        Periods(period, m.content - 2 * m.pad, Modifier.zIndex(1f), onPeriod)
                        Top(board, worn, waiting, m.content - 2 * m.pad, m.body * .85f, moves, onOpen)
                    }
                }
                if (rest.isNotEmpty()) item("kepala") { Box(Modifier.padding(horizontal = m.pad.dp).widthIn(max = ROW_MAX.dp)) { RestTitle(period, moves.isNotEmpty()) } }
                rows(rest, worn, moves, m.pad, onOpen)
            }
            VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
        }
        MineBar(board, worn, m.pad, moves, onOpen)
    }
}

/** Lebar terbesar baris di jendela satu kolom. */
internal const val ROW_MAX = 760

private fun LazyListScope.rows(rest: List<LeaderEntry>, worn: Map<String, Equipped>, moves: Map<String, Int>, pad: Float, onOpen: (String) -> Unit) = items(rest, { it.uid }) { e ->
    Box(Modifier.padding(horizontal = pad.dp).widthIn(max = ROW_MAX.dp)) { RankRow(remember(e, worn[e.uid]) { Person.of(e, worn[e.uid]) }, e.rank, e.exp, move = moves[e.uid]) { onOpen(e.uid) } }
}

@Composable
private fun Heading() = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text("Top Leaderboard", fontSize = (LocalMetrics.current.h2 * 1.3f).coerceAtMost(40f).sp, fontWeight = FontWeight.Bold)
    Text("Peringkat EXP dari menonton di NinoNime dan membaca di Ninokuu.", fontSize = 14.sp, lineHeight = 21.sp, color = Nn.Soft)
}

/** Pilihan periode selebar [room]; namanya disingkat kalau tidak muat. */
@Composable
private fun Periods(now: LeaderPeriod, room: Float, modifier: Modifier, onPick: (LeaderPeriod) -> Unit) {
    val each = ((room - 6f) / LeaderPeriod.entries.size).coerceAtMost(122f)
    PeriodSwitch(LeaderPeriod.entries.map { if (each >= 96f) it.label else it.short }, now.ordinal, each.dp, modifier.background(Nn.S1, CircleShape), Nn.Gold) { onPick(LeaderPeriod.entries[it]) }
}

/** Kepala daftar: isi daftarnya di kiri, periode EXP-nya di kanan. */
@Composable
private fun RestTitle(period: LeaderPeriod, compared: Boolean) = Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 18.dp, top = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    Column {
        Text("Peringkat 4 ke bawah", fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
        if (compared) Text("Naik turun dari minggu lalu", fontSize = 13.sp, lineHeight = 17.sp, color = Nn.Mu)
    }
    Text("EXP ${period.tag.lowercase()}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nn.Mu)
}

/** Tiga besar, atau keterangan selama papannya kosong. Fotonya sebesar yang muat di [width] x [height]. */
@Composable
private fun Top(board: LeaderBoard?, worn: Map<String, Equipped>, waiting: Boolean, width: Float, height: Float, moves: Map<String, Int>, onOpen: (String) -> Unit) {
    val first = minOf(width * .15f + 36f, height * .22f).coerceIn(88f, 190f)
    if (board?.items.isNullOrEmpty()) Text(
        if (board != null) "Belum ada peringkat di periode ini." else if (Leader.failed) "Peringkat belum bisa dimuat. Cek internetmu, lalu buka lagi." else "Memuat peringkat…",
        Modifier.padding(vertical = 90.dp), fontSize = 14.5.sp, color = TealText, textAlign = TextAlign.Center,
    ) else BoardSwap(board, waiting) { b -> BigThree(b?.items.orEmpty(), worn, first, moves = moves, onOpen = onOpen) }
}

private val LeaderPeriod.short get() = when (this) { LeaderPeriod.Day -> "Hari"; LeaderPeriod.Week -> "7D"; LeaderPeriod.LastWeek -> "Lalu"; LeaderPeriod.Month -> "30D"; LeaderPeriod.All -> "ALL" }
