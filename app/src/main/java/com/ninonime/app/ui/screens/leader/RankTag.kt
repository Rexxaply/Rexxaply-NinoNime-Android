package com.ninonime.app.ui.screens.leader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Level
import com.ninonime.app.data.LevelInfo
import com.ninonime.app.ui.screens.RankEmblem
import com.ninonime.app.ui.screens.RankTier

/* Tulisan halaman Level & Rank. Berkas ini juga dipakai PC (bersama.txt), jadi tidak boleh memakai apa pun yang hanya ada di Android. */

private fun tierOf(lvi: LevelInfo) = Level.ladder.indexOfFirst { lvi.lv in it.from..it.to }.coerceIn(0, RankTier.ALL.size - 1)

/** Bayangan tulisan di atas gambar nameplate, supaya terbaca di gambar seterang apa pun. */
@Composable
internal fun onPlate(): TextStyle = LocalTextStyle.current.copy(shadow = PLATE_SHADOW)
private val PLATE_SHADOW = Shadow(Color.Black.copy(alpha = .85f), Offset(0f, 2f), 7f)

private val HEX = GenericShape { s, _ ->
    val k = s.height * .5f
    moveTo(k, 0f); lineTo(s.width - k, 0f); lineTo(s.width, s.height / 2); lineTo(s.width - k, s.height); lineTo(k, s.height); lineTo(0f, s.height / 2); close()
}

/**
 * Label rank ramping (nama rank + level); warnanya mengikuti tingkat rank. [emblem] = lambang bersayap ranknya di ujung kiri, sedikit lebih tinggi
 * dari labelnya, dan levelnya tidak ditulis karena tampil di luar label ([LevelText]). [animate] = lambangnya bergerak.
 */
@Composable
internal fun RankChip(lvi: LevelInfo, size: Float = 9f, modifier: Modifier = Modifier, emblem: Boolean = false, animate: Boolean = false) {
    val tier = tierOf(lvi); val t = RankTier.ALL[tier]
    // nama panjang (Hero of Legend, Dragon Emperor) sedikit lebih kecil supaya tetap muat
    val fs = if (lvi.rank.length > 10) size * (if (emblem) .84f else .9f) else size
    val side = (size * 1.2f).dp; val wing = (size * 2.5f).dp
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        Row(
            (if (emblem) Modifier.padding(start = wing * .42f) else Modifier).clip(HEX).background(Brush.horizontalGradient(listOf(t.border1, t.border2, t.border1))).padding(1.3.dp)
                .clip(HEX).background(Brush.verticalGradient(listOf(t.bgStart, t.bgEnd))).padding(start = if (emblem) wing * .6f else side, end = side, top = (size * .22f).dp, bottom = (size * .22f).dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(lvi.rank.uppercase(), color = t.textColor, fontSize = fs.sp, lineHeight = (size * 1.35f).sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            if (!emblem) Text("${lvi.lv}", color = t.border1, fontSize = fs.sp, lineHeight = (size * 1.35f).sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
        }
        if (emblem) RankEmblem(tier, lvi.rank, size = wing, animate = animate)
    }
}

/** "Lv. 17" sewarna ranknya, untuk di luar label rank. */
@Composable
internal fun LevelText(lvi: LevelInfo, size: Float, modifier: Modifier = Modifier) = Text(
    "Lv. ${lvi.lv}", color = RankTier.ALL[tierOf(lvi)].border1, fontSize = size.sp, lineHeight = (size * 1.3f).sp,
    fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false, style = onPlate(), modifier = modifier,
)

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
