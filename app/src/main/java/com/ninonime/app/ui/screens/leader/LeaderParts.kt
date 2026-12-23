package com.ninonime.app.ui.screens.leader

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Cosmetics
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.LevelInfo
import com.ninonime.app.data.Supa
import com.ninonime.app.ui.screens.Frames
import com.ninonime.app.ui.screens.RankTier
import com.ninonime.app.ui.theme.Nn

internal val TEAL = Color(0xFF3DD6EE)
internal val TEAL_TX = Color(0xFFA5F0FF)
/** Latar biru kartu peringkat (halaman penuh dan kartu Beranda). */
internal val TEAL_BACK = Brush.linearGradient(listOf(Color(0xFF1C7184), Color(0xFF0D3A4C), Color(0xFF0A2231)))
/** Bayangan tulisan di atas gambar nameplate, supaya terbaca di gambar seterang apa pun. */
@Composable
internal fun onPlate(): TextStyle = LocalTextStyle.current.copy(shadow = PLATE_SHADOW)
private val PLATE_SHADOW = Shadow(Color.Black.copy(alpha = .85f), Offset(0f, 2f), 7f)

/** Emas, perak, perunggu. */
internal fun medalOf(rank: Int) = when (rank) { 1 -> Color(0xFFF2B33D); 2 -> Color(0xFFC9D2E3); else -> Color(0xFFE39A55) }

internal fun isMe(uid: String) = uid.isNotEmpty() && uid == Supa.session?.userId

/** Kosmetik terpasang untuk semua [uids], satu permintaan. null = belum selesai dimuat (bingkai lama jangan ditampilkan dulu). */
@Composable
internal fun rememberWorn(uids: List<String>): State<Map<String, Equipped>?> = produceState(
    uids.mapNotNull { u -> Cosmetics.peek(u)?.let { u to it } }.toMap().takeIf { it.size == uids.size }, uids,
) { value = Cosmetics.equippedMany(uids) }

@Composable
internal fun Modifier.tap(onClick: () -> Unit): Modifier = clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onClick)

private val HEX = GenericShape { s, _ ->
    val k = s.height * .5f
    moveTo(k, 0f); lineTo(s.width - k, 0f); lineTo(s.width, s.height / 2); lineTo(s.width - k, s.height); lineTo(k, s.height); lineTo(0f, s.height / 2); close()
}

/** Label rank ramping (nama rank + level) untuk baris yang juga memuat EXP; warnanya mengikuti tingkat rank. */
@Composable
internal fun RankChip(lvi: LevelInfo, size: Float = 9f, modifier: Modifier = Modifier) {
    val t = RankTier.ALL[Frames.tierOf(lvi.lv).coerceIn(0, RankTier.ALL.size - 1)]
    // nama panjang (Hero of Legend, Dragon Emperor) sedikit lebih kecil supaya EXP di sebelahnya tetap muat
    val fs = if (lvi.rank.length > 10) size * .9f else size
    Row(
        modifier.clip(HEX).background(Brush.horizontalGradient(listOf(t.border1, t.border2, t.border1))).padding(1.3.dp)
            .clip(HEX).background(Brush.verticalGradient(listOf(t.bgStart, t.bgEnd))).padding(horizontal = (size * 1.2f).dp, vertical = (size * .22f).dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(lvi.rank.uppercase(), color = t.textColor, fontSize = fs.sp, lineHeight = (size * 1.35f).sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
        Text("${lvi.lv}", color = t.border1, fontSize = fs.sp, lineHeight = (size * 1.35f).sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
    }
}

/** Penanda baris milik sendiri. */
@Composable
internal fun MeTag() = Text(
    "Kamu", color = Color(0xFF1A1200), fontSize = 10.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false,
    modifier = Modifier.clip(CircleShape).background(Nn.Gold).padding(horizontal = 7.dp, vertical = 1.dp),
)

@Composable
internal fun leaderShimmer(): Brush {
    val inf = rememberInfiniteTransition(label = "lbShimmer")
    val t by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart), label = "lbT")
    val x = -400f + t * 1800f
    return Brush.linearGradient(listOf(Nn.S1, Nn.S2, Nn.S1), start = Offset(x, 0f), end = Offset(x + 400f, 160f))
}
