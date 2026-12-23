package com.ninonime.app.ui.screens.leader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.CosmeticItem
import com.ninonime.app.data.LeaderEntry
import com.ninonime.app.data.LevelInfo
import com.ninonime.app.ui.screens.Frames
import com.ninonime.app.ui.screens.NameplateBg
import com.ninonime.app.ui.screens.RankTier
import com.ninonime.app.ui.screens.VerifiedBadge

/**
 * Label juara di bawah fotonya: nameplate tampil terang memenuhi label (gambarnya di kanan), nama dan rank di kiri di atas bayangan tipis.
 * Garis tepi dan permata di kedua sisi berwarna ranknya. Tanpa nameplate = latar rank polos.
 */
@Composable
internal fun ChampionLabel(e: LeaderEntry, lvi: LevelInfo, plate: CosmeticItem?, fs: Float, modifier: Modifier = Modifier) {
    val t = RankTier.ALL[Frames.tierOf(lvi.lv).coerceIn(0, RankTier.ALL.size - 1)]
    val shape = RoundedCornerShape((fs * .95f).dp)
    Box(
        modifier.height((fs * 3.6f).dp).drawBehind {
            val r = 4.dp.toPx(); val cy = size.height / 2
            for (cx in floatArrayOf(0f, size.width)) drawPath(Path().apply { moveTo(cx, cy - r); lineTo(cx + r, cy); lineTo(cx, cy + r); lineTo(cx - r, cy); close() }, t.border1)
        }.clip(shape).background(Brush.verticalGradient(listOf(t.bgStart, t.bgEnd))),
    ) {
        if (plate != null) {
            NameplateBg(plate, Modifier.matchParentSize(), animated = false, cover = true)
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to Color(0x9E06080E), .55f to Color(0x4D06080E), .85f to Color.Transparent)))
        }
        Column(Modifier.fillMaxSize().padding(horizontal = (fs * .62f).dp), verticalArrangement = Arrangement.Center) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                FitText(e.name, Color.White, fs * 1.04f, fs * .72f, FontWeight.ExtraBold, Modifier.weight(1f, fill = false))
                if (e.verified) VerifiedBadge((fs * .92f).dp)
            }
            FitText("${lvi.rank.uppercase()} Lv.${lvi.lv}", t.border1, fs * .66f, fs * .44f, FontWeight.ExtraBold)
        }
        Box(Modifier.matchParentSize().border(1.5.dp, Brush.horizontalGradient(listOf(t.border1, t.border2, t.border1)), shape))
    }
}

/** Teks satu baris yang mengecil otomatis (dari [maxSp] sampai [minSp]) bila tidak muat; baru dipotong "…" kalau di ukuran terkecil pun masih kepanjangan. */
@Composable
internal fun FitText(text: String, color: Color, maxSp: Float, minSp: Float, weight: FontWeight, modifier: Modifier = Modifier) {
    var size by remember(text, maxSp) { mutableFloatStateOf(maxSp) }
    Text(
        text, color = color, fontSize = size.sp, fontWeight = weight, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, modifier = modifier,
        lineHeight = (size * 1.25f).sp, letterSpacing = 0.sp, style = onPlate(),
        onTextLayout = { if (it.hasVisualOverflow && size > minSp) size = (size - .5f).coerceAtLeast(minSp) },
    )
}
