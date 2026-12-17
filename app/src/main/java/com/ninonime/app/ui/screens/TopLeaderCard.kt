package com.ninonime.app.ui.screens

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Cosmetics
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.Leader
import com.ninonime.app.data.LeaderEntry
import com.ninonime.app.data.LeaderPeriod
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val PERIODS = listOf("ALL" to LeaderPeriod.All, "30D" to LeaderPeriod.Month, "7D" to LeaderPeriod.Week)
private val LEADER_SLIDE = tween<Float>(520, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f))
private val TEAL = Color(0xFF3DD6EE)
private val TEAL_TX = Color(0xFFA5F0FF)
private val GOLD = Color(0xFFF2B33D)
private const val CONTENT_H = 158

/**
 * Kartu Top Leader Beranda (HP): judul + saklar ALL · 30D · 7D (indikator "morph": sisi kiri/kanan bergerak dengan permulaan berbeda sehingga
 * memanjang lalu menyusut), bisa digeser (HorizontalPager) dan berpindah otomatis ALL → 30D → 7D → ALL seperti carousel Top 10.
 * Kiri juara 1, kanan juara 2 & 3, lalu #4 dan #5.
 */
@Composable
internal fun TopLeaderCard(glowFirst: Boolean = false) {
    val open = LocalOpenTab.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = 0, pageCount = { PERIODS.size })
    val sel = pager.currentPage
    val dragging by pager.interactionSource.collectIsDraggedAsState()
    var interactTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Account.profile != null) { for ((_, p) in PERIODS) Leader.load(p, limit = 5) }
    // auto-berpindah ALL → 30D → 7D → ALL tiap 3,8 dtk (sama seperti Top 10); berhenti saat disentuh/digeser & reset setelah interaksi manual
    LaunchedEffect(pager, dragging, pager.isScrollInProgress, interactTick) {
        if (dragging || pager.isScrollInProgress) return@LaunchedEffect
        while (true) {
            delay(3800)
            if (!dragging && !pager.isScrollInProgress) {
                val next = (pager.currentPage + 1) % PERIODS.size
                pager.animateScrollToPage(next, animationSpec = LEADER_SLIDE)
            }
        }
    }
    val shape = RoundedCornerShape(26.dp)
    val t = rememberFxTick(); val fxOn = LocalFxOn.current
    Column(
        Modifier.fillMaxWidth().clip(shape)
            // ketuk di mana pun pada kartu = buka papan peringkat periode yang sedang tampil (saklar periode punya ketukannya sendiri)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { Leader.openPeriod = PERIODS[sel].second; open("leader") }
            .background(Brush.linearGradient(listOf(Color(0xFF1C7184), Color(0xFF0D3A4C), Color(0xFF0A2231))))
            .border(1.dp, TEAL.copy(alpha = .45f), shape)
            .drawBehind {
                // bintang kecil berkedip (satu jam bersama; hanya gambar ulang)
                val tt = fxTick(t, fxOn) * .04f
                val pts = listOf(Triple(.07f, .20f, 0f), Triple(.52f, .10f, 1.7f), Triple(.93f, .34f, 3.1f), Triple(.40f, .62f, 4.4f), Triple(.95f, .80f, 2.2f), Triple(.20f, .92f, 5.3f))
                for ((x, y, ph) in pts) {
                    val a = .15f + .45f * (.5f + .5f * kotlin.math.sin(tt * 2.2f + ph))
                    val c = Offset(size.width * x, size.height * y); val d = 3.dp.toPx()
                    drawLine(Color.White.copy(alpha = a), Offset(c.x - d, c.y), Offset(c.x + d, c.y), d * .4f)
                    drawLine(Color.White.copy(alpha = a), Offset(c.x, c.y - d), Offset(c.x, c.y + d), d * .4f)
                }
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { Leader.openPeriod = PERIODS[sel].second; open("leader") },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                CrownIcon(20.dp)
                // "›" memakai gaya yang sama persis dengan judul (ukuran, ketebalan, warna, jarak huruf)
                Text("TOP LEADERBOARD ›", color = TEAL_TX, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = .6.sp, maxLines = 1, softWrap = false)
            }
            PeriodSwitch(sel) { i ->
                interactTick++
                if (i != pager.currentPage) scope.launch { pager.animateScrollToPage(i, animationSpec = LEADER_SLIDE) }
            }
        }
        HorizontalPager(
            state = pager,
            beyondViewportPageCount = 1,
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { i ->
            LeaderBody(PERIODS[i].second, open, glowFirst)
        }
        Dots(sel)
    }
}

/** Saklar periode: indikator tebal yang "meregang" — sisi depan bergerak cepat, sisi belakang menyusul (morph ala iOS). */
@Composable
private fun PeriodSwitch(sel: Int, onSel: (Int) -> Unit) {
    val segW = 44.dp; val h = 30.dp
    var prev by remember { mutableIntStateOf(sel) }
    val right = sel >= prev
    LaunchedEffect(sel) { prev = sel }
    val left by animateFloatAsState(sel.toFloat(), spring(.78f, if (right) 240f else 560f), label = "indL")
    val rightEdge by animateFloatAsState(sel + 1f, spring(.78f, if (right) 560f else 240f), label = "indR")
    Box(Modifier.height(h).width(segW * PERIODS.size).clip(CircleShape).background(Color(0x40000000))) {
        Box(
            Modifier.offset(x = segW * left).width(segW * (rightEdge - left)).fillMaxHeight().padding(2.dp).clip(CircleShape).background(TEAL),
        )
        Row(Modifier.fillMaxSize()) {
            for ((i, p) in PERIODS.withIndex()) {
                val on = i == sel
                val col by animateFloatAsState(if (on) 1f else 0f, tween(200), label = "swTx")
                Box(
                    Modifier.width(segW).fillMaxHeight().clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onSel(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(p.first, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = lerpColor(Color(0xFF8FB9C4), Color(0xFF062B36), col), maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

private fun lerpColor(a: Color, b: Color, f: Float) = androidx.compose.ui.graphics.lerp(a, b, f)

@Composable
private fun Dots(sel: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        for (i in PERIODS.indices) {
            val w by animateDpAsState(if (i == sel) 16.dp else 5.dp, spring(.8f, 400f), label = "dot")
            Box(Modifier.padding(horizontal = 2.dp).height(5.dp).width(w).clip(CircleShape).background(if (i == sel) TEAL else Color.White.copy(alpha = .25f)))
        }
    }
}

@Composable
private fun LeaderBody(period: LeaderPeriod, open0: (String) -> Unit, glowFirst: Boolean) {
    // di kartu Beranda, ketuk juara mana pun membuka papan peringkat (bukan profil)
    val open: (String) -> Unit = { Leader.openPeriod = period; open0("leader") }
    val board = Leader.boards[period]
    val items = board?.items.orEmpty()
    Box(Modifier.fillMaxWidth().height(CONTENT_H.dp)) {
        when {
            items.isEmpty() && (board != null || Leader.failed) ->
                Text("Belum ada peringkat", color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.align(Alignment.Center))
            items.isEmpty() -> Box(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = .06f)))
            else -> {
                val uids = items.take(5).map { it.uid }
                val eqN by produceState<Map<String, Equipped>?>(
                    uids.mapNotNull { u -> Cosmetics.peek(u)?.let { u to it } }.toMap().takeIf { it.size == uids.size }, uids,
                ) { value = Cosmetics.equippedMany(uids) }
                val eqs = eqN ?: emptyMap(); val ready = eqN != null
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items.getOrNull(0)?.let { First(it, eqs[it.uid], !ready, open, Modifier.width(112.dp).fillMaxHeight(), glowFirst) }
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth().height(70.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (r in 1..2) items.getOrNull(r)?.let { Mid(it, r + 1, eqs[it.uid], !ready, open, Modifier.weight(1f).fillMaxHeight()) } ?: Spacer(Modifier.weight(1f))
                        }
                        for (r in 3..4) items.getOrNull(r)?.let { Small(it, r + 1, eqs[it.uid], !ready, open) }
                    }
                }
            }
        }
    }
}

private fun click(uid: String, open: (String) -> Unit) = { open("profile/$uid") }

@Composable
private fun First(e: LeaderEntry, eq: Equipped?, hold: Boolean, open: (String) -> Unit, modifier: Modifier, glow: Boolean = false) {
    val shape = RoundedCornerShape(20.dp)
    val t = rememberFxTick(); val fxOn = LocalFxOn.current
    Column(
        modifier.clip(shape).background(Brush.verticalGradient(listOf(GOLD.copy(alpha = .26f), GOLD.copy(alpha = .08f)))).border(1.5.dp, GOLD.copy(alpha = .65f), shape)
            // ornamen & cahaya juara 1 (hanya Beranda NinoNime): sorot emas dari atas + pendar di belakang avatar + kerlip bintang; satu jam bersama, hanya gambar ulang
            .then(if (!glow) Modifier else Modifier.drawBehind {
                val tt = fxTick(t, fxOn) * .04f
                val pulse = .5f + .5f * kotlin.math.sin(tt * 1.6f)
                val c = Offset(size.width / 2f, size.height * .36f)
                drawCircle(Brush.radialGradient(listOf(GOLD.copy(alpha = .34f + .18f * pulse), Color.Transparent), c, size.width * (.72f + .06f * pulse)), size.width * .8f, c)
                drawRect(Brush.verticalGradient(listOf(Color(0xFFFFE08A).copy(alpha = .22f + .08f * pulse), Color.Transparent), 0f, size.height * .55f), size = androidx.compose.ui.geometry.Size(size.width, size.height * .55f))
                val d = 3.dp.toPx()
                val pts = listOf(Triple(.14f, .16f, 0f), Triple(.86f, .12f, 1.9f), Triple(.10f, .52f, 3.3f), Triple(.90f, .58f, 4.6f), Triple(.30f, .88f, 2.4f), Triple(.78f, .90f, 5.5f))
                for ((x, y, ph) in pts) {
                    val a = .25f + .65f * (.5f + .5f * kotlin.math.sin(tt * 2.6f + ph))
                    val o = Offset(size.width * x, size.height * y); val k = d * (.7f + .5f * a)
                    drawLine(Color(0xFFFFE9A8).copy(alpha = a), Offset(o.x - k, o.y), Offset(o.x + k, o.y), k * .4f)
                    drawLine(Color(0xFFFFE9A8).copy(alpha = a), Offset(o.x, o.y - k), Offset(o.x, o.y + k), k * .4f)
                }
            })
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = click(e.uid, open)).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Box(contentAlignment = Alignment.TopCenter) {
            Box(Modifier.padding(top = 10.dp)) { CosmeticAvatar(e.name, e.avatar, e.frame, e.total, e.role, eq?.frame, 54.dp, animated = true, hold = hold) }
            CrownIcon(20.dp, Modifier.align(Alignment.TopCenter))
            RankBadge(1, Modifier.align(Alignment.BottomEnd).offset(x = 6.dp, y = 2.dp), 22.dp)
        }
        Spacer(Modifier.height(6.dp))
        Text(e.name, color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(fmtExpShort(e.exp), color = GOLD, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
        Text("EXP", color = Nn.Mu, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Mid(e: LeaderEntry, rank: Int, eq: Equipped?, hold: Boolean, open: (String) -> Unit, modifier: Modifier) {
    val c = if (rank == 2) Color(0xFFC9D2E3) else Color(0xFFD9904A)
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(shape).background(Brush.verticalGradient(listOf(c.copy(alpha = .22f), c.copy(alpha = .07f)))).border(1.3.dp, c.copy(alpha = .55f), shape)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = click(e.uid, open)).padding(horizontal = 7.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Box { CosmeticAvatar(e.name, e.avatar, e.frame, e.total, e.role, eq?.frame, 26.dp, animated = true, hold = hold); RankBadge(rank, Modifier.align(Alignment.BottomEnd).offset(x = 5.dp, y = 4.dp), 15.dp) }
            // sisa lebar dipakai angka EXP (rata kanan); font mengecil bertahap agar ratusan ribu / jutaan tetap utuh
            val ex = fmtExpShort(e.exp)
            Text(ex, color = Nn.Tx, fontSize = when { ex.length >= 9 -> 10.sp; ex.length >= 7 -> 11.5.sp; else -> 13.sp }, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false, textAlign = TextAlign.End, modifier = Modifier.weight(1f).padding(start = 8.dp))
        }
        Text(e.name, color = Nn.Tx, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Small(e: LeaderEntry, rank: Int, eq: Equipped?, hold: Boolean, open: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = click(e.uid, open)).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("$rank", color = Nn.Mu, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(12.dp))
        CosmeticAvatar(e.name, e.avatar, e.frame, e.total, e.role, eq?.frame, 24.dp, animated = false, hold = hold)
        Text(e.name, color = Nn.Soft, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(fmtExpShort(e.exp), color = Nn.Tx, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}
