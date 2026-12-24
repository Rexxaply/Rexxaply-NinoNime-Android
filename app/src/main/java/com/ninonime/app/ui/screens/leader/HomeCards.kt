package com.ninonime.app.ui.screens.leader

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Leader
import com.ninonime.app.data.LeaderPeriod
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.screens.CrownIcon
import com.ninonime.app.ui.screens.LocalFxOn
import com.ninonime.app.ui.screens.fxTick
import com.ninonime.app.ui.screens.rememberFxTick
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val PERIODS = listOf("ALL" to LeaderPeriod.All, "30D" to LeaderPeriod.Month, "7D" to LeaderPeriod.Week)
private val LEADER_SLIDE = tween<Float>(520, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f))
/** Lebar isi minimal supaya tiga (landscape) atau dua kartu masih lega; di bawahnya satu kartu bergeser seperti di HP. */
private val WIDE3 = 838.dp
private val WIDE2 = 560.dp

/**
 * Top Leaderboard di Beranda NinoNime dan Ninokuu. HP: satu kartu bersaklar periode. Tablet landscape: tiga kartu berdampingan
 * (Hari Ini, Minggu Ini, Semua Waktu); tablet potret: dua kartu, supaya kartunya tidak melar ke samping. [glow] = pendar emas di juara 1.
 */
@Composable
internal fun TopLeaderSection(glow: Boolean = true) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val cfg = LocalConfiguration.current
    val shown = when {
        cfg.screenWidthDp > cfg.screenHeightDp && maxWidth >= WIDE3 -> listOf(LeaderPeriod.Day, LeaderPeriod.Week, LeaderPeriod.All)
        maxWidth >= WIDE2 -> listOf(LeaderPeriod.Week, LeaderPeriod.All)
        else -> null
    }
    if (shown == null) PagerCard(glow)
    else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
            CrownIcon(23.dp)
            Text("Top Leaderboard", style = MaterialTheme.typography.titleLarge, maxLines = 1)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { for (p in shown) PeriodCard(p, glow, Modifier.weight(1f)) }
    }
}

/** Satu periode dalam satu kartu (tablet). */
@Composable
private fun PeriodCard(period: LeaderPeriod, glow: Boolean, modifier: Modifier) {
    val open = LocalOpenTab.current
    val all = { Leader.openPeriod = period; open("leader") }
    LaunchedEffect(period, Account.profile != null) { Leader.load(period, limit = 5) }
    Column(modifier.cardBack(all).padding(horizontal = 12.dp).padding(top = 10.dp, bottom = 13.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            CrownIcon(20.dp)
            Text(period.label, color = Nn.Tx, fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("Lihat semua", color = TEAL_TX, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.clip(CircleShape).background(Color(0x47000000)).clickable(onClick = all).padding(horizontal = 13.dp, vertical = 5.dp))
        }
        LeaderBody(period, glow, all)
    }
}

/**
 * Kartu HP: judul + saklar ALL · 30D · 7D (indikator "morph": sisi kiri/kanan bergerak dengan permulaan berbeda sehingga memanjang lalu menyusut),
 * bisa digeser (HorizontalPager) dan berpindah otomatis ALL → 30D → 7D → ALL seperti carousel Top 10.
 */
@Composable
private fun PagerCard(glow: Boolean) {
    val open = LocalOpenTab.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = 0, pageCount = { PERIODS.size })
    val sel = pager.currentPage
    val dragging by pager.interactionSource.collectIsDraggedAsState()
    var interactTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Account.profile != null) { for ((_, p) in PERIODS) Leader.load(p, limit = 5) }
    // auto-berpindah tiap 3,8 dtk (sama seperti Top 10); berhenti saat disentuh/digeser & reset setelah interaksi manual
    LaunchedEffect(pager, dragging, pager.isScrollInProgress, interactTick) {
        if (dragging || pager.isScrollInProgress) return@LaunchedEffect
        while (true) {
            delay(3800)
            if (!dragging && !pager.isScrollInProgress) pager.animateScrollToPage((pager.currentPage + 1) % PERIODS.size, animationSpec = LEADER_SLIDE)
        }
    }
    val go = { p: LeaderPeriod -> Leader.openPeriod = p; open("leader") }
    Column(Modifier.fillMaxWidth().cardBack { go(PERIODS[pager.currentPage].second) }.padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                CrownIcon(20.dp)
                Text("TOP LEADERBOARD ›", color = TEAL_TX, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = .6.sp, maxLines = 1, softWrap = false)
            }
            PeriodSwitch(PERIODS.map { it.first }, sel) { i ->
                interactTick++
                if (i != pager.currentPage) scope.launch { pager.animateScrollToPage(i, animationSpec = LEADER_SLIDE) }
            }
        }
        HorizontalPager(state = pager, beyondViewportPageCount = 1, pageSpacing = 12.dp, modifier = Modifier.fillMaxWidth()) { i ->
            LeaderBody(PERIODS[i].second, glow) { go(PERIODS[i].second) }
        }
        Dots(PERIODS.size, sel)
    }
}

/** Latar biru kartu dengan bintang kecil berkedip; ketuk di mana pun = buka papan peringkat periode yang sedang tampil. */
@Composable
private fun Modifier.cardBack(onClick: () -> Unit): Modifier {
    val shape = RoundedCornerShape(26.dp)
    val t = rememberFxTick(); val fxOn = LocalFxOn.current
    return clip(shape).tap(onClick).background(TEAL_BACK).border(1.dp, TEAL.copy(alpha = .45f), shape).drawBehind {
        val tt = fxTick(t, fxOn) * .04f // satu jam bersama; hanya gambar ulang
        for ((x, y, ph) in STARS) {
            val a = .15f + .45f * (.5f + .5f * kotlin.math.sin(tt * 2.2f + ph))
            val c = Offset(size.width * x, size.height * y); val d = 3.dp.toPx()
            drawLine(Color.White.copy(alpha = a), Offset(c.x - d, c.y), Offset(c.x + d, c.y), d * .4f)
            drawLine(Color.White.copy(alpha = a), Offset(c.x, c.y - d), Offset(c.x, c.y + d), d * .4f)
        }
    }
}

private val STARS = listOf(Triple(.07f, .20f, 0f), Triple(.52f, .10f, 1.7f), Triple(.93f, .34f, 3.1f), Triple(.40f, .62f, 4.4f), Triple(.95f, .80f, 2.2f), Triple(.20f, .92f, 5.3f))
