package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.LeaderEntry
import com.ninonime.app.data.Level
import com.ninonime.app.ui.theme.Nn

/**
 * Kartu "The Big 3" halaman Level & Rank (mengikuti video referensi): latar gradasi teal dengan sorotan lampu ke juara 1, judul bermahkota + tag periode,
 * avatar, nama, EXP besar, pil level (emblem rank + "Lv. N"), dan blok podium bernomor 2 · 1 · 3 (perak, emas, perunggu) yang menempel di dasar kartu.
 * Widget Beranda tetap memakai podium mini lama.
 */
@Composable
internal fun BigThree(items: List<LeaderEntry>, periodLabel: String, onOpen: (String) -> Unit, modifier: Modifier = Modifier, eqs: Map<String, Equipped> = emptyMap(), eqsReady: Boolean = true) {
    val shape = RoundedCornerShape(24.dp)
    val tick = rememberFxTick(); val fxOn = LocalFxOn.current // satu jam efek bersama; dibaca hanya saat menggambar
    Column(
        modifier.clip(shape).border(1.dp, Color(0x2238BDF8), shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF0F3A45), Color(0xFF0B2230), Color(0xFF0A1420))))
            .drawBehind { spotlight(fxTick(tick, fxOn) * 0.04f) },
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            CrownIcon(20.dp)
            Spacer(Modifier.width(8.dp))
            Text("The Big 3", color = Nn.Tx, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            Text(
                periodLabel, color = Nn.Soft, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = .10f)).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            Slot(items.getOrNull(1), 2, 62.dp, 54.dp, onOpen, Modifier.weight(1f), eqs, eqsReady)
            Slot(items.getOrNull(0), 1, 84.dp, 82.dp, onOpen, Modifier.weight(1.12f), eqs, eqsReady)
            Slot(items.getOrNull(2), 3, 62.dp, 42.dp, onOpen, Modifier.weight(1f), eqs, eqsReady)
        }
    }
}

private class Rise(val x: Float, val phase: Float, val speed: Float, val r: Float, val color: Color)
private val RISERS = listOf(
    Rise(.50f, .00f, .13f, 2.4f, Color.White), Rise(.42f, .18f, .10f, 1.8f, Color(0xFF7DE8F5)), Rise(.58f, .36f, .12f, 2.0f, Color(0xFFFFE08A)),
    Rise(.34f, .55f, .09f, 1.6f, Color.White), Rise(.66f, .72f, .11f, 2.2f, Color(0xFF7DE8F5)), Rise(.47f, .85f, .14f, 1.5f, Color(0xFFFFE08A)),
    Rise(.26f, .08f, .08f, 1.7f, Color(0xFF7DE8F5)), Rise(.74f, .28f, .09f, 1.9f, Color.White), Rise(.54f, .62f, .10f, 1.4f, Color.White),
    Rise(.16f, .45f, .07f, 1.5f, Color(0xFFFFE08A)), Rise(.84f, .66f, .08f, 1.6f, Color(0xFF7DE8F5)), Rise(.38f, .92f, .12f, 1.8f, Color.White),
)

/**
 * Latar kartu: sorot cahaya dari atas tepat ke juara 1 (kerucut melebar + inti terang, bernapas pelan, dengan kolam cahaya di blok juara 1)
 * dan bintang-bintang kecil yang naik pelan lalu memudar. [t] = detik (dari jam efek bersama); 0 = diam.
 */
private fun DrawScope.spotlight(t: Float) {
    val w = size.width; val h = size.height
    val breath = .85f + .15f * kotlin.math.sin(t * 1.6f)
    val cone = Path().apply { moveTo(w * .43f, 0f); lineTo(w * .57f, 0f); lineTo(w * .86f, h); lineTo(w * .14f, h); close() }
    drawPath(cone, Brush.verticalGradient(listOf(Color(0x4D29D3E6).copy(alpha = .30f * breath), Color(0x1A29D3E6).copy(alpha = .12f * breath), Color.Transparent), 0f, h * .92f))
    val core = Path().apply { moveTo(w * .47f, 0f); lineTo(w * .53f, 0f); lineTo(w * .62f, h * .78f); lineTo(w * .38f, h * .78f); close() }
    drawPath(core, Brush.verticalGradient(listOf(Color.White.copy(alpha = .20f * breath), Color(0xFF7DE8F5).copy(alpha = .08f * breath), Color.Transparent), 0f, h * .78f))
    val pool = Offset(w / 2, h * .42f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFF29D3E6).copy(alpha = .26f * breath), Color.Transparent), pool, w * .36f), w * .36f, pool)
    val base = Offset(w / 2, h * .94f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFF2B33D).copy(alpha = .22f * breath), Color.Transparent), base, w * .30f), w * .30f, base)
    // bintang diam kecil (hiasan)
    val dim = Color.White.copy(alpha = .30f)
    for ((x, y, r) in listOf(Triple(.08f, .20f, 2.0f), Triple(.92f, .14f, 2.4f), Triple(.12f, .55f, 1.5f), Triple(.90f, .50f, 1.7f))) {
        val cx = w * x; val cy = h * y; val d = r.dp.toPx()
        drawLine(dim, Offset(cx - d * 2, cy), Offset(cx + d * 2, cy), d * .5f); drawLine(dim, Offset(cx, cy - d * 2), Offset(cx, cy + d * 2), d * .5f)
    }
    // bintang yang naik dari dasar ke atas, kedip halus; posisi hanya fungsi t (tanpa alokasi)
    for (p in RISERS) {
        val life = (t * p.speed + p.phase) % 1f
        val a = kotlin.math.sin(Math.PI * life).toFloat()
        val cx = w * p.x + kotlin.math.sin((life * 2f + p.phase) * Math.PI).toFloat() * w * .015f
        val cy = h * (.96f - life * .92f)
        val tw = a * (.7f + .3f * kotlin.math.sin(t * 5f + p.phase * 9f))
        val d = p.r.dp.toPx()
        drawCircle(p.color.copy(alpha = .30f * tw), d * 2.2f, Offset(cx, cy))
        drawLine(p.color.copy(alpha = .95f * tw), Offset(cx - d * 2.2f, cy), Offset(cx + d * 2.2f, cy), d * .55f)
        drawLine(p.color.copy(alpha = .95f * tw), Offset(cx, cy - d * 2.2f), Offset(cx, cy + d * 2.2f), d * .55f)
    }
}

@Composable
private fun Slot(e: LeaderEntry?, rank: Int, avatar: Dp, blockH: Dp, onOpen: (String) -> Unit, modifier: Modifier, eqs: Map<String, Equipped>, eqsReady: Boolean) {
    val lvi = remember(e?.total, e?.role) { e?.let { Level.of(it.total, it.role) } }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.fillMaxWidth().then(
                if (e != null) Modifier.clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onOpen(e.uid) } else Modifier,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.height(30.dp), contentAlignment = Alignment.BottomCenter) { if (rank == 1) CrownIcon(32.dp) }
            // slot avatar berukuran tetap (avatar + 14 dp): bingkai berbeda-beda ukuran layoutnya, tanpa ini jarak ke label berubah-ubah antar juara dan periode
            Box(Modifier.size(avatar + 14.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.wrapContentSize(Alignment.Center, unbounded = true)) {
                    if (e != null) CosmeticAvatar(e.name, e.avatar, e.frame, e.total, e.role, eqs[e.uid]?.frame, avatar, animated = true, hold = !eqsReady)
                    else Box(Modifier.padding(4.dp).size(avatar + 6.dp).clip(CircleShape).background(Color.White.copy(alpha = .08f)))
                }
            }
            if (e != null && lvi != null) {
                Spacer(Modifier.height(2.dp))
                PodiumTag(e, lvi, eqs)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(fmtExp(e.exp), color = if (rank == 1) Color(0xFFF2B33D) else Nn.Tx, fontSize = if (rank == 1) 19.sp else 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
                    Spacer(Modifier.width(3.dp))
                    Text("EXP", color = Nn.Mu, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(bottom = 2.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        // blok podium bernomor (menempel ke dasar kartu)
        val (c1, c2) = when (rank) {
            1 -> Color(0xFFF2B33D) to Color(0xFF8A5A12)
            2 -> Color(0xFFC9D2E3) to Color(0xFF4B5568)
            else -> Color(0xFFD9904A) to Color(0xFF6B3F17)
        }
        Box(
            Modifier.fillMaxWidth().height(blockH).clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                .background(Brush.verticalGradient(listOf(c1.copy(alpha = .38f), c2.copy(alpha = .55f))))
                .border(1.dp, c1.copy(alpha = .45f), RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)),
            contentAlignment = Alignment.TopCenter,
        ) {
            Text("$rank", color = c1, fontSize = if (rank == 1) 34.sp else 28.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** Pil level ringkas: emblem rank v2 + "Lv. N" (nama rank lengkap ada di profil), berborder warna rank. */

/** Teks satu baris yang mengecil otomatis (dari [maxSp] sampai [minSp]) bila tidak muat; baru dipotong "…" kalau di ukuran terkecil pun masih kepanjangan. */
@Composable
private fun FitText(text: String, color: Color, maxSp: Float, minSp: Float, weight: FontWeight, modifier: Modifier = Modifier, spacing: Float = 0f) {
    var size by remember(text) { androidx.compose.runtime.mutableFloatStateOf(maxSp) }
    Text(
        text, color = color, fontSize = size.sp, fontWeight = weight, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, modifier = modifier,
        lineHeight = (size * 1.1f).sp, letterSpacing = spacing.sp,
        onTextLayout = { if (it.hasVisualOverflow && size > minSp) size = (size - .5f).coerceAtLeast(minSp) },
    )
}

/**
 * Label juara di dalam kolom podium, tepat di atas EXP. Dua baris dibungkus satu border bergaya rank (gradasi + garis tepi + permata di kedua sisi,
 * digambar langsung supaya bisa memanjang ke bawah): baris 1 = nama (mengecil otomatis sesuai panjang) + ikon rank, baris 2 = nama rank + level.
 * Latar bagian dalam = nameplate Discord pemain (diredupkan agar teks terbaca), gelap polos bila tidak punya.
 */
@Composable
private fun PodiumTag(e: LeaderEntry, lvi: com.ninonime.app.data.LevelInfo, eqs: Map<String, Equipped>) {
    val ti = Frames.tierOf(lvi.lv).coerceIn(0, RankTier.ALL.size - 1)
    val tier = RankTier.ALL[ti]
    val plate = eqs[e.uid]?.nameplate
    val shape = RoundedCornerShape(12.dp)
    val inner = RoundedCornerShape(8.dp)
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 3.dp)
            .drawBehind {
                // permata kecil di tengah kedua sisi, ciri bingkai rank
                val r = 4.dp.toPx(); val cy = size.height / 2
                for (cx in floatArrayOf(0f, size.width)) {
                    val d = Path().apply { moveTo(cx, cy - r); lineTo(cx + r, cy); lineTo(cx, cy + r); lineTo(cx - r, cy); close() }
                    drawPath(d, tier.border1)
                }
            }
            .clip(shape).background(Brush.verticalGradient(listOf(tier.bgStart, tier.bgEnd)))
            .border(1.2.dp, Brush.horizontalGradient(listOf(tier.border1, tier.border2, tier.border1)), shape)
            .padding(2.dp),
    ) {
        Box(Modifier.fillMaxWidth().clip(inner).then(if (plate == null) Modifier.background(Color(0x66000000)) else Modifier)) {
            if (plate != null) {
                NameplateBg(plate, Modifier.matchParentSize(), animated = false, cover = true)
                Box(Modifier.matchParentSize().background(Color(0x59000000)))
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    FitText(e.name, Nn.Tx, maxSp = 13f, minSp = 9f, weight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                    RankEmblem(ti, lvi.rank, size = 16.dp)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    FitText(lvi.rank.uppercase(), tier.textColor, maxSp = 8.5f, minSp = 6f, weight = FontWeight.ExtraBold, modifier = Modifier.weight(1f, fill = false), spacing = -.2f)
                    Text("Lv.${lvi.lv}", color = tier.textColor.copy(alpha = .75f), fontSize = 8.5.sp, lineHeight = 9.5.sp, letterSpacing = (-.2).sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
