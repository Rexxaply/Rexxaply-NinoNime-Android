package com.ninonime.desktop.ui.leader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.Leader
import com.ninonime.app.data.LeaderBoard
import com.ninonime.app.data.LeaderEntry
import com.ninonime.app.data.LeaderPeriod
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.SettingsPage

/** Halaman Top Leaderboard. */
@Composable
internal fun LeaderScreen() {
    val nav = LocalNavigator.current
    var period by rememberSaveable { mutableStateOf(Leader.openPeriod) }
    LaunchedEffect(period) { Leader.load(period) }
    val shown = rememberBoard(period)
    LeaderContent(shown.board, rememberWorn(shown.board), period, { period = it; Leader.openPeriod = it }, shown.waiting) { nav.profile = it }
}

/** Tiga besar di podium, posisimu sendiri, lalu peringkat 4 ke bawah. Semuanya bisa diklik untuk membuka profilnya. */
@Composable
internal fun LeaderContent(board: LeaderBoard?, worn: Map<String, Equipped>, period: LeaderPeriod, onPeriod: (LeaderPeriod) -> Unit, waiting: Boolean = false, onOpen: (String) -> Unit) = SettingsPage("Top Leaderboard", "Peringkat EXP dari menonton di NinoNime dan membaca di Ninokuu.", 1040) {
    val m = LocalMetrics.current; val wide = m.content >= 900; val shape = RoundedCornerShape(26.dp)
    val items = board?.items.orEmpty()
    Column(Modifier.fillMaxWidth().clip(shape).background(TealBack).border(1.dp, Teal.copy(alpha = .4f), shape).padding(horizontal = if (wide) 26.dp else 12.dp).padding(top = 18.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
        PeriodSwitch(LeaderPeriod.entries.map { if (wide) it.label else it.short }, period.ordinal, if (wide) 122.dp else 62.dp) { onPeriod(LeaderPeriod.entries[it]) }
        if (items.isEmpty()) Text(if (board != null) "Belum ada peringkat di periode ini." else if (Leader.failed) "Peringkat belum bisa dimuat. Periksa koneksi internetmu, lalu buka lagi." else "Memuat peringkat…", Modifier.padding(vertical = 90.dp), fontSize = 14.5.sp, color = TealText, textAlign = TextAlign.Center)
        else BoardSwap(board, waiting) { b -> Podium(b?.items.orEmpty(), worn, wide, onOpen = onOpen) }
    }
    if (board != null) BoardSwap(board, waiting) { Group("Posisi kamu") {
        val mine = it?.me
        if (mine != null) LeaderRow(mine, worn[mine.uid], wide, Nn.S1) { onOpen(mine.uid) }
        else Text(if (Account.profile?.role == "developer") "Akun developer tidak ikut peringkat." else "Kamu belum punya EXP di periode ini. Tonton satu episode atau baca satu chapter untuk masuk.", Modifier.fillMaxWidth().background(Nn.S1, RoundedCornerShape(16.dp)).padding(20.dp), fontSize = 14.sp, lineHeight = 21.sp, color = Nn.Soft)
    } }
    if (items.size > 3) Group("Peringkat 4 ke bawah") { BoardSwap(board, waiting) { b -> Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp)) { b?.items.orEmpty().drop(3).forEach { e: LeaderEntry -> LeaderRow(e, worn[e.uid], wide, Nn.S1) { onOpen(e.uid) } } } } }
}

private val LeaderPeriod.short get() = when (this) { LeaderPeriod.Day -> "Hari"; LeaderPeriod.Week -> "7D"; LeaderPeriod.LastWeek -> "Lalu"; LeaderPeriod.Month -> "30D"; LeaderPeriod.All -> "ALL" }

@Composable
private fun Group(title: String, rows: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(9.dp)) {
    Box(Modifier.padding(start = 4.dp)) { Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Nn.Soft) }
    rows()
}
