package com.ninonime.app.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Level

internal object Frames {
    fun tierOf(lv: Int) = Level.ladder.indexOfFirst { lv in it.from..it.to }.coerceAtLeast(0)
}

/** Tingkat bingkai yang dipakai: "rank:N" memilih bingkai rank ke-N (1..8) yang sudah terlewat, selain itu mengikuti rank saat ini. */
internal fun effTier(frame: String, tier: Int): Int =
    (if (frame.startsWith("rank:")) frame.substring(5).toIntOrNull()?.minus(1) ?: tier else tier).coerceIn(0, 7)

/**
 * Bingkai di atas avatar: WebP animasi Sovereign (lihat [Sov]). Bingkai "rank"/"rank:N" mengikuti rank, id toko "sov_NN" memakai bingkai spesial.
 * Di Android < 9 atau bila gambar gagal dimuat dipakai cincin polos berwarna rank.
 */
@Composable
internal fun Modifier.frameRing(frame: String, rankColor: Color, tier: Int): Modifier {
    val res = Sov.avatarRes(frame, effTier(frame, tier))
    val t by rememberInfiniteTransition(label = "frame").animateFloat(
        0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart), label = "t",
    )
    val ctx = LocalContext.current
    return drawWithContent {
        drawContent()
        val hole = size.minDimension / 2 - 4.5.dp.toPx()   // sedikit di bawah tepi avatar, supaya tidak ada celah
        // membaca t = gambar ulang tiap frame supaya WebP animasi bergerak
        if (t >= 2f || !Sov.drawAvatar(this, ctx, res, hole)) {
            drawCircle(rankColor, radius = hole + 1.5.dp.toPx(), style = Stroke(2.5.dp.toPx()))
        }
    }
}

/** Ruang tambahan di sekeliling avatar agar sayap/api/kristal bingkai tidak terpotong dan tidak menimpa teks di sebelahnya. */
internal fun frameMargin(frame: String, tier: Int, size: androidx.compose.ui.unit.Dp): androidx.compose.ui.unit.Dp {
    if (!Sov.supported) return 0.dp
    return ((size / 2 - 4.5.dp) * Sov.avScale() - size / 2).coerceAtLeast(0.dp) * .6f
}
