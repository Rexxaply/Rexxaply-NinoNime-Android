package com.ninonime.app.ui.screens.leader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.Leader
import com.ninonime.app.data.LeaderEntry
import com.ninonime.app.data.LeaderPeriod
import com.ninonime.app.ui.screens.CosmeticAvatar
import com.ninonime.app.ui.screens.CrownIcon
import com.ninonime.app.ui.screens.LocalFxOn
import com.ninonime.app.ui.screens.NameplateBg
import com.ninonime.app.ui.screens.RankBadge
import com.ninonime.app.ui.screens.fmtExpShort
import com.ninonime.app.ui.screens.fxTick
import com.ninonime.app.ui.screens.rememberFxTick
import com.ninonime.app.ui.screens.rememberNameplateInfo
import com.ninonime.app.ui.theme.Nn

/** Isi kartu Beranda: juara 1 di kiri, juara 2 dan 3 di kanan atas, lalu #4 dan #5. Semuanya berlatar nameplate pemakainya. */
@Composable
internal fun LeaderBody(period: LeaderPeriod, glow: Boolean, onOpen: () -> Unit) {
    val board = Leader.boards[period]
    val items = board?.items.orEmpty()
    Box(Modifier.fillMaxWidth().height(168.dp)) {
        when {
            items.isEmpty() && (board != null || Leader.failed) -> Text("Belum ada peringkat", color = TEAL_TX, fontSize = 12.sp, modifier = Modifier.align(Alignment.Center))
            items.isEmpty() -> Box(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = .06f)))
            else -> {
                val worn by rememberWorn(remember(items) { items.take(5).map { it.uid } })
                val eqs = worn
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items.getOrNull(0)?.let { First(it, eqs?.get(it.uid), eqs == null, glow, Modifier.weight(.52f).fillMaxHeight(), onOpen) }
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (r in 1..2) items.getOrNull(r)?.let { Mid(it, r + 1, eqs?.get(it.uid), eqs == null, Modifier.weight(1f).fillMaxHeight(), onOpen) } ?: Spacer(Modifier.weight(1f))
                        }
                        for (r in 3..4) items.getOrNull(r)?.let { Small(it, r + 1, eqs?.get(it.uid), eqs == null, onOpen) } ?: Spacer(Modifier.height(35.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun First(e: LeaderEntry, eq: Equipped?, hold: Boolean, glow: Boolean, modifier: Modifier, onOpen: () -> Unit) = PlateTile(eq?.nameplate, medalOf(1), 55.dp, 18.dp, modifier.tap(onOpen)) {
    if (glow) Glow(Modifier.matchParentSize())
    Column(Modifier.fillMaxSize().padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.padding(top = 20.dp).size(50.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.wrapContentSize(Alignment.Center, unbounded = true)) { CosmeticAvatar(e.name, e.avatar, e.frame, e.total, e.role, eq?.frame, 48.dp, animated = true, hold = hold) }
            CrownIcon(22.dp, Modifier.align(Alignment.TopCenter).offset(y = (-17).dp))
        }
        FitText(e.name, Nn.Tx, 14f, 10f, FontWeight.ExtraBold, Modifier.padding(top = 11.dp))
        FitText(fmtExpShort(e.exp), Nn.Gold, 18f, 11f, FontWeight.ExtraBold)
    }
}

/** Pendar emas dan kerlip bintang di belakang foto juara 1; satu jam bersama, hanya gambar ulang. */
@Composable
private fun Glow(modifier: Modifier) {
    val t = rememberFxTick(); val fxOn = LocalFxOn.current
    Box(modifier.clip(RoundedCornerShape(18.dp)).drawBehind {
        val tt = fxTick(t, fxOn) * .04f
        val pulse = .5f + .5f * kotlin.math.sin(tt * 1.6f); val gold = medalOf(1)
        val c = Offset(size.width / 2f, size.height * .28f)
        drawCircle(Brush.radialGradient(listOf(gold.copy(alpha = .30f + .16f * pulse), Color.Transparent), c, size.width * (.62f + .06f * pulse)), size.width * .7f, c)
        val d = 3.dp.toPx()
        for ((x, y, ph) in SPARKS) {
            val a = .25f + .65f * (.5f + .5f * kotlin.math.sin(tt * 2.6f + ph))
            val o = Offset(size.width * x, size.height * y); val k = d * (.7f + .5f * a)
            drawLine(Color(0xFFFFE9A8).copy(alpha = a), Offset(o.x - k, o.y), Offset(o.x + k, o.y), k * .4f)
            drawLine(Color(0xFFFFE9A8).copy(alpha = a), Offset(o.x, o.y - k), Offset(o.x, o.y + k), k * .4f)
        }
    })
}

private val SPARKS = listOf(Triple(.14f, .12f, 0f), Triple(.86f, .09f, 1.9f), Triple(.10f, .42f, 3.3f), Triple(.90f, .46f, 4.6f))

@Composable
private fun Mid(e: LeaderEntry, rank: Int, eq: Equipped?, hold: Boolean, modifier: Modifier, onOpen: () -> Unit) = PlateTile(eq?.nameplate, medalOf(rank), 46.dp, 18.dp, modifier.tap(onOpen)) {
    // kotak sempit (HP kecil, dua kartu di tablet potret): angka EXP pindah ke bawah nama supaya tetap utuh
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val slim = maxWidth < 100.dp
        val exp = @Composable { max: Float -> FitText(fmtExpShort(e.exp), if (slim) Nn.Gold else Nn.Tx, max, 7.5f, FontWeight.ExtraBold) }
        Column(Modifier.fillMaxSize().padding(start = 10.dp, end = 8.dp, top = 11.dp, bottom = 6.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(27.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.wrapContentSize(Alignment.Center, unbounded = true)) { CosmeticAvatar(e.name, e.avatar, e.frame, e.total, e.role, eq?.frame, 27.dp, animated = true, hold = hold) }
                    RankBadge(rank, Modifier.align(Alignment.BottomEnd).offset(x = 5.dp, y = 4.dp), 15.dp)
                }
                if (!slim) Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { exp(13f) }
            }
            Column {
                Text(e.name, color = Nn.Tx, fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = onPlate())
                if (slim) exp(11.5f)
            }
        }
    }
}

@Composable
private fun Small(e: LeaderEntry, rank: Int, eq: Equipped?, hold: Boolean, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(12.dp); val plate = eq?.nameplate; val mine = isMe(e.uid)
    val art = plate?.let { rememberNameplateInfo(it.staticUrl).reserve } ?: 0f
    Box(Modifier.fillMaxWidth().height(35.dp).tap(onOpen)) {
        Box(Modifier.matchParentSize().clip(shape).background(Color(0x59081220))) { if (plate != null) NameplateBg(plate, Modifier.matchParentSize(), animated = false, cover = true) }
        if (mine) Box(Modifier.matchParentSize().border(1.4.dp, Nn.Gold, shape))
        // EXP berhenti sebelum gambar nameplate
        Row(Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp + (35.dp * PLATE_ASPECT * art).coerceAtMost(52.dp)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("$rank", color = Nn.Soft, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
            Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) { Box(Modifier.wrapContentSize(Alignment.Center, unbounded = true)) { CosmeticAvatar(e.name, e.avatar, e.frame, e.total, e.role, eq?.frame, 21.dp, animated = false, hold = hold) } }
            Text(e.name, color = Nn.Tx, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = onPlate(), modifier = Modifier.weight(1f))
            Text(fmtExpShort(e.exp), color = Nn.Gold, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false, style = onPlate())
        }
    }
}
