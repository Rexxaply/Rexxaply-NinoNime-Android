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

/** Detak sederhana supaya WebP animasi digambar ulang tiap frame. */

/**
 * Label nama rank. Tema 0–7 (tema rank) memakai lencana v2 [RankBadgeV2] (emblem sayap + kilau; [animate] menyalakan animasinya, ikut saklar efek);
 * [label] = teks utama lencana v2 (kosong = nama rank), [sub] = teks kedua yang lebih redup di sebelahnya (mis. "Lv. 70"). Tema spesial 8+ (dari toko) tetap pita WebP animasi (Sov) yang melebar mengikuti teks.
 */
@Composable
internal fun RankPlate(rank: String, tier: Int, modifier: Modifier = Modifier, animate: Boolean = false, label: String? = null, sub: String? = null, ornate: Boolean = false) {
    val ti = tier.coerceIn(0, Sov.COUNT - 1)
    if (ti < RankTier.ALL.size && ornate) { // bingkai v3 berornamen (Profil/Edit Profil): tinggi modifier = tinggi seluruh bingkai
        val fx = LocalFxOn.current.value
        BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
            RankFrame(ti, label ?: rank, height = if (maxHeight.value.isFinite() && maxHeight < 400.dp) maxHeight else 48.dp, animate = animate && fx, sub = sub)
        }
        return
    }
    if (ti < RankTier.ALL.size) {
        val fx = LocalFxOn.current.value
        BoxWithConstraints(modifier.height(40.dp), contentAlignment = Alignment.Center) {
            RankBadgeV2(RankTier.ALL[ti], label ?: rank.uppercase(), height = maxHeight, animate = animate && fx, sub = sub)
        }
        return
    }
    val th = Sov.theme[ti]
    val ctx = LocalContext.current
    val t = rememberFxTick()
    val fxOn = LocalFxOn.current
    BoxWithConstraints(modifier.height(40.dp), contentAlignment = Alignment.Center) {
        val h = maxHeight
        // ukuran huruf mengecil bila tidak muat (mis. DRAGON EMPEROR di kartu profil), supaya tidak terpotong
        val pad = h * .42f
        val avail = if (maxWidth.value.isFinite() && maxWidth < 2000.dp) maxWidth - pad * 2 - h * .12f else 4000.dp
        val fs = minOf(h.value * .38f, avail.value / (rank.length * .72f + .3f)).coerceAtLeast(7f)
        Box(
            Modifier.padding(horizontal = h * .06f).drawBehind {
                if (fxTick(t, fxOn) < 0) return@drawBehind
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
