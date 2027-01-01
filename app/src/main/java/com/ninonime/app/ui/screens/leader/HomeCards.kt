package com.ninonime.app.ui.screens.leader

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.Leader
import com.ninonime.app.data.LeaderEntry
import com.ninonime.app.data.LeaderPeriod
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.common.NameText
import com.ninonime.app.ui.common.lookOf
import com.ninonime.app.ui.screens.CosmeticAvatar
import com.ninonime.app.ui.screens.NameplateBg
import com.ninonime.app.ui.screens.fmtExpShort
import com.ninonime.app.ui.screens.rememberNameplateInfo
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val PERIODS = listOf("ALL" to LeaderPeriod.All, "30D" to LeaderPeriod.Month, "7D" to LeaderPeriod.Week)
private val LEADER_SLIDE = tween<Float>(520, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f))
private val CardShape = RoundedCornerShape(26.dp)
private val ROW_H = 40.dp
/** Selebar ini tiga besar dan peringkat 4 ke bawah bersebelahan; di bawahnya satu kolom yang bergeser antar periode. */
private val SIDE_BY_SIDE = 560.dp

/** Top Leaderboard di Beranda NinoNime dan Ninokuu: versi ringkas halaman Level & Rank, dengan panggung tiga besar yang sama ([BigThree]). */
@Composable
internal fun TopLeaderSection() = BoxWithConstraints(Modifier.fillMaxWidth()) { if (maxWidth >= SIDE_BY_SIDE) WideCard(maxWidth) else PagerCard() }

/** Latar kartu: lampu sorot halamannya di atas warna gelap. Ketuk di mana pun = buka papan peringkatnya. */
@Composable
private fun Modifier.stage(onClick: () -> Unit) = clip(CardShape).tap(onClick).background(Color(0xFF0D1622)).background(STAGE_GLOW).border(1.dp, TEAL.copy(alpha = .22f), CardShape).lamp(gems = false)

@Composable
private fun CardHead(at: Int, onPick: (Int) -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Row(Modifier.weight(1f), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
        Text("Top Leaderboard", color = Nn.Tx, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
        Icon(NnIcons.get("chev", 2.2f), null, Modifier.size(15.dp), Nn.Soft)
    }
    PeriodSwitch(PERIODS.map { it.first }, at, onSel = onPick)
}

/**
 * HP: bisa digeser (HorizontalPager) dan berpindah otomatis ALL → 30D → 7D → ALL seperti carousel Top 10. Saklarnya "morph": sisi kiri dan kanan
 * indikatornya bergerak dengan permulaan berbeda sehingga memanjang lalu menyusut.
 */
@Composable
private fun PagerCard() {
    val open = LocalOpenTab.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = 0, pageCount = { PERIODS.size })
    val dragging by pager.interactionSource.collectIsDraggedAsState()
    var interactTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Account.profile != null) { for ((_, p) in PERIODS) Leader.load(p, limit = 5) }
    // berhenti saat disentuh/digeser & mulai lagi setelah interaksi manual
    LaunchedEffect(pager, dragging, pager.isScrollInProgress, interactTick) {
        if (dragging || pager.isScrollInProgress) return@LaunchedEffect
        while (true) {
            delay(3800)
            if (!dragging && !pager.isScrollInProgress) pager.animateScrollToPage((pager.currentPage + 1) % PERIODS.size, animationSpec = LEADER_SLIDE)
        }
    }
    val go = { p: LeaderPeriod -> Leader.openPeriod = p; open("leader") }
    Column(Modifier.fillMaxWidth().stage { go(PERIODS[pager.currentPage].second) }.padding(top = 14.dp, bottom = 12.dp)) {
        Box(Modifier.padding(start = 16.dp, end = 12.dp)) {
            CardHead(pager.currentPage) { i ->
                interactTick++
                if (i != pager.currentPage) scope.launch { pager.animateScrollToPage(i, animationSpec = LEADER_SLIDE) }
            }
        }
        HorizontalPager(state = pager, beyondViewportPageCount = 1, modifier = Modifier.fillMaxWidth()) { i ->
            val p = PERIODS[i].second
            Shown(p, 5, 300.dp, Modifier.padding(horizontal = 10.dp)) { items, worn ->
                Column(Modifier.padding(horizontal = 10.dp), Arrangement.spacedBy(7.dp)) {
                    BigThree(items.take(3), worn, PodiumSize.Card, { go(p) }, Modifier.fillMaxWidth().padding(bottom = 6.dp))
                    // tempat peringkat 4 dan 5 tetap ada walau kosong, supaya tinggi kartunya sama di semua periode
                    for (r in 3..4) items.getOrNull(r)?.let { Small(it, r + 1, worn?.get(it.uid), worn == null) { go(p) } } ?: Box(Modifier.height(ROW_H))
                }
            }
        }
    }
}

/** Tablet: tiga besar di kiri, peringkat 4 ke bawah di kanan. */
@Composable
private fun WideCard(width: Dp) {
    val open = LocalOpenTab.current
    var at by remember { mutableIntStateOf(0) }
    val period = PERIODS[at].second
    val big = width >= 720.dp; val rows = if (big) 5 else 4
    val all = { Leader.openPeriod = period; open("leader") }
    LaunchedEffect(period, Account.profile != null) { Leader.load(period, limit = 3 + rows) }
    Column(Modifier.fillMaxWidth().stage(all).padding(start = 18.dp, end = 16.dp, top = 14.dp, bottom = 16.dp)) {
        CardHead(at) { at = it }
        Shown(period, 3 + rows, if (big) 285.dp else 235.dp) { items, worn ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
                BigThree(items.take(3), worn, if (big) PodiumSize.Phone else PodiumSize.Card, { all() }, Modifier.weight(1.1f))
                Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { for (r in 3 until 3 + rows) items.getOrNull(r)?.let { Small(it, r + 1, worn?.get(it.uid), worn == null, all) } }
            }
        }
    }
}

/** Isi papan [period], atau tempat setinggi [height] selama belum ada isinya. */
@Composable
private fun Shown(period: LeaderPeriod, count: Int, height: Dp, modifier: Modifier = Modifier, content: @Composable (List<LeaderEntry>, Map<String, Equipped>?) -> Unit) {
    val board = Leader.boards[period]; val items = board?.items.orEmpty()
    if (items.isEmpty()) Box(modifier.fillMaxWidth().padding(top = 12.dp).height(height), Alignment.Center) {
        if (board != null || Leader.failed) Text(if (board != null) "Belum ada peringkat" else "Peringkat belum bisa dimuat", color = TEAL_TX, fontSize = 12.5.sp)
        else Box(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = .04f)))
    } else {
        val worn by rememberWorn(remember(items, count) { items.take(count).map { it.uid } })
        content(items, worn)
    }
}

/** Peringkat 4 ke bawah, berlatar nameplate pemakainya. */
@Composable
private fun Small(e: LeaderEntry, rank: Int, eq: Equipped?, hold: Boolean, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(13.dp); val plate = eq?.nameplate
    val art = plate?.let { rememberNameplateInfo(it.staticUrl).reserve } ?: 0f
    Box(Modifier.fillMaxWidth().height(ROW_H).tap(onOpen)) {
        Box(Modifier.matchParentSize().clip(shape).background(Color(0x66060A12))) { if (plate != null) NameplateBg(plate, Modifier.matchParentSize(), animated = false, cover = true) }
        if (isMe(e.uid)) Box(Modifier.matchParentSize().border(1.4.dp, Nn.Gold, shape))
        // EXP berhenti sebelum gambar nameplate
        Row(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp + (ROW_H * PLATE_ASPECT * art).coerceAtMost(56.dp)), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Text("$rank", color = Nn.Soft, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
            Box(Modifier.size(28.dp), Alignment.Center) { Box(Modifier.wrapContentSize(Alignment.Center, unbounded = true)) { CosmeticAvatar(e.name, e.avatar, e.frame, e.total, e.role, eq?.frame, 23.dp, animated = true, hold = hold) } }
            NameText(e.name, lookOf("user", e.uid, isMe(e.uid)), 13f, Nn.Tx, Modifier.weight(1f), style = onPlate())
            Text(fmtExpShort(e.exp), color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false, style = onPlate())
        }
    }
}
