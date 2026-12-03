package com.ninonime.app.ui.screens

import android.graphics.RectF
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text

private const val LB_W = 400f; private const val LB_H = 100f; private const val LB_CAP = 60f
private const val NP_W = 520f; private const val NP_H = 120f; private const val NP_CAP = 54f

/** Detak sederhana supaya WebP animasi digambar ulang tiap frame. */
@Composable
internal fun rememberFxTick(): Float {
    val t by rememberInfiniteTransition(label = "sovTick").animateFloat(0f, 1f, infiniteRepeatable(tween(3000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    return t
}

/** Label nama rank: pita WebP animasi (Sov) yang melebar mengikuti teks. Rank 1–3 polos, makin tinggi makin megah. */
@Composable
internal fun RankPlate(rank: String, tier: Int, modifier: Modifier = Modifier) {
    val ti = tier.coerceIn(0, Sov.COUNT - 1)
    val th = Sov.theme[ti]
    val ctx = LocalContext.current
    val t = rememberFxTick()
    BoxWithConstraints(modifier.height(40.dp), contentAlignment = Alignment.Center) {
        val h = maxHeight
        // ukuran huruf mengecil bila tidak muat (mis. DRAGON EMPEROR di kartu profil), supaya tidak terpotong
        val pad = h * .42f
        val avail = if (maxWidth.value.isFinite() && maxWidth < 2000.dp) maxWidth - pad * 2 - h * .12f else 4000.dp
        val fs = minOf(h.value * .38f, avail.value / (rank.length * .72f + .3f)).coerceAtLeast(7f)
        Box(
            Modifier.padding(horizontal = h * .06f).drawBehind {
                if (t >= 2f) return@drawBehind
                val d = Sov.load(ctx, Sov.labelRes(ti), 400, 100) ?: return@drawBehind
                val k = size.height / (LB_H * .88f)
                drawIntoCanvas { c -> Sov.threeSlice(c.nativeCanvas, d, LB_W, LB_H, LB_CAP, RectF(-10f * k, -6f * k, size.width + 10f * k, size.height + 6f * k), k) }
            }.padding(horizontal = pad),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                rank.uppercase(), fontSize = fs.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (fs * .06f).sp,
                color = if (ti < 3) th.c3.copy(alpha = .9f) else Color.White, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
            )
        }
    }
}

/** Latar nama pengirim (rank 4 ke atas): 3-slice WebP animasi di belakang teks. Rank 1–3 tanpa latar. */
@Composable
internal fun Modifier.nameplate(tier: Int): Modifier {
    val ti = tier.coerceIn(0, Sov.COUNT - 1)
    if (!Sov.supported || Sov.nameplateRes(ti) == 0) return this
    val ctx = LocalContext.current
    val t = rememberFxTick()
    return this.drawBehind {
        if (t >= 2f) return@drawBehind
        val d = Sov.load(ctx, Sov.nameplateRes(ti), 520, 120) ?: return@drawBehind
        val k = size.height / (NP_H * .87f)
        drawIntoCanvas { c -> Sov.threeSlice(c.nativeCanvas, d, NP_W, NP_H, NP_CAP, RectF(-14f * k, -8f * k, size.width + 14f * k, size.height + 8f * k), k) }
    }
}
