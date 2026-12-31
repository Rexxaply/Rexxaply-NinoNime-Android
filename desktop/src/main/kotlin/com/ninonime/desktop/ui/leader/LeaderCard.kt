package com.ninonime.desktop.ui.leader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.Leader
import com.ninonime.app.data.LeaderBoard
import com.ninonime.app.data.LeaderPeriod
import com.ninonime.app.data.Supa
import com.ninonime.app.ui.screens.leader.STAGE_GLOW
import com.ninonime.app.ui.screens.leader.lamp
import com.ninonime.desktop.account.Person
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.account.FxScope
import com.ninonime.desktop.ui.common.SectionTitle

private val PERIODS = listOf(LeaderPeriod.All, LeaderPeriod.Month, LeaderPeriod.Week)
private val SHORT = listOf("ALL", "30D", "7D")
private const val SHOWN = 6

/** Seksi Top Leaderboard di Beranda NinoNime dan Ninokuu. Versi ringkas halamannya: tiga besar di panggung yang sama, peringkat 4 sampai 6 di sebelahnya. */
@Composable
internal fun LeaderSection() {
    val nav = LocalNavigator.current
    var at by rememberSaveable { mutableIntStateOf(0) }
    val period = PERIODS[at]
    LaunchedEffect(Supa.session?.userId, period) { Leader.load(period, limit = SHOWN) }
    val shown = rememberBoard(period)
    LeaderCard(shown.board, rememberWorn(shown.board), at, { at = it }, { Leader.openPeriod = period; nav.go(Route.Leaders) }, shown.waiting) { nav.profile = it }
}

@Composable
internal fun LeaderCard(board: LeaderBoard?, worn: Map<String, Equipped>, at: Int, onPeriod: (Int) -> Unit, onAll: () -> Unit, waiting: Boolean = false, onOpen: (String) -> Unit) = FxScope {
    val m = LocalMetrics.current; val shape = RoundedCornerShape(26.dp)
    val side = m.content >= 960
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Top Leaderboard", "leader", Teal, onAll)
        Box(Modifier.padding(horizontal = m.pad.dp).fillMaxWidth().clip(shape).background(Color(0xFF0D1622)).background(STAGE_GLOW).border(1.dp, Teal.copy(alpha = .22f), shape).lamp(gems = false)) {
            val items = board?.items.orEmpty()
            val rest = @Composable { b: LeaderBoard? -> Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp)) { b?.items.orEmpty().drop(3).take(3).forEach { e -> RankRow(remember(e, worn[e.uid]) { Person.of(e, worn[e.uid]) }, e.rank, e.exp) { onOpen(e.uid) } } } }
            val switch = @Composable { PeriodSwitch(SHORT, at, 54.dp, tint = Nn.Gold, onPick = onPeriod) }
            when {
                // selama dimuat tingginya sudah seperti kartu yang terisi, jadi isi di bawahnya tidak terdorong
                items.isEmpty() -> Column(Modifier.fillMaxWidth().height(if (board != null || Leader.failed) 262.dp else if (side) 330.dp else 570.dp).padding(18.dp), horizontalAlignment = Alignment.End) {
                    switch()
                    Box(Modifier.fillMaxWidth().weight(1f), Alignment.Center) { Text(if (board != null) "Belum ada peringkat di periode ini." else if (Leader.failed) "Peringkat belum bisa dimuat." else "Memuat peringkat…", fontSize = 14.sp, color = TealText, textAlign = TextAlign.Center) }
                }
                side -> Row(Modifier.padding(start = 26.dp, end = 22.dp, top = 14.dp, bottom = 20.dp), Arrangement.spacedBy(30.dp), Alignment.CenterVertically) {
                    BoardSwap(board, waiting, Modifier.weight(1.15f)) { b -> Box(Modifier.fillMaxWidth(), Alignment.Center) { BigThree(b?.items.orEmpty(), worn, 108f, onOpen = onOpen) } }
                    Column(Modifier.weight(1f), Arrangement.spacedBy(14.dp), Alignment.End) { switch(); BoardSwap(board, waiting) { rest(it) } }
                }
                else -> Column(Modifier.padding(horizontal = 14.dp, vertical = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
                    switch(); BoardSwap(board, waiting) { b -> BigThree(b?.items.orEmpty(), worn, (m.content * .15f + 28f).coerceIn(84f, 108f), onOpen = onOpen) }
                    if (items.size > 3) BoardSwap(board, waiting) { rest(it) }
                }
            }
        }
    }
}
