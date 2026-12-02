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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.ninonime.app.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Level

/** Desain satu bingkai avatar: warna sapuan melingkar, tebal (dp), cahaya di luar, dan apakah berputar pelan. */
internal class FrameDef(val colors: List<Color>, val width: Float, val glow: Boolean, val spin: Boolean)

internal object Frames {
    private fun c(vararg v: Long) = v.map { Color(it) }
    /** Bingkai toko / pendukung. Kunci sama dengan kolom id di nn_frame_shop. */
    private val SHOP = mapOf(
        "aurora" to FrameDef(c(0xFF4FE3B8, 0xFF6FD0FF, 0xFFC49BFF, 0xFF4FE3B8), 3.5f, glow = false, spin = false),
        "sakura" to FrameDef(c(0xFFFF8DBB, 0xFFFFD1E3, 0xFFFF6FA3, 0xFFFF8DBB), 3.5f, glow = false, spin = false),
        "api" to FrameDef(c(0xFF3B82F6, 0xFF7DD3FC, 0xFF1D4ED8, 0xFF3B82F6), 3.5f, glow = true, spin = false),
        "kristal" to FrameDef(c(0xFFE0F7FF, 0xFFA5B4FC, 0xFFFFFFFF, 0xFF67E8F9, 0xFFE0F7FF), 3.5f, glow = true, spin = false),
        "emas" to FrameDef(c(0xFFF7C14E, 0xFFFFF1B8, 0xFFC98A12, 0xFFF7C14E), 4.5f, glow = true, spin = true),
        "galaksi" to FrameDef(c(0xFF7C3AED, 0xFFEC4899, 0xFF22D3EE, 0xFF7C3AED), 4.5f, glow = true, spin = true),
    )

    /** Bingkai rank: warna rank, makin tinggi rank makin tebal, rank 5+ bercahaya, rank tertinggi berputar. */
    private fun rank(color: Color, tier: Int) = FrameDef(
        listOf(color, androidx.compose.ui.graphics.lerp(color, Color.White, .5f), color), 2.5f + tier * .25f, glow = tier >= 4, spin = tier >= 7,
    )

    fun def(id: String, rankColor: Color, tier: Int): FrameDef = SHOP[id] ?: rank(rankColor, tier)
    val known get() = SHOP.keys
    fun tierOf(lv: Int) = Level.ladder.indexOfFirst { lv in it.from..it.to }.coerceAtLeast(0)
}

/** Efek partikel tiap rank: warna, jumlah, dan apakah melayang naik (api/bara) atau mengorbit dan berkedip. */
private class Fx(val color: Color, val n: Int, val rise: Boolean)
private val FX = listOf(
    Fx(Color(0xFFFFD27A), 14, false), Fx(Color(0xFF7FD6FF), 16, false), Fx(Color(0xFFFFD27A), 12, false), Fx(Color(0xFFFF7A3A), 16, true),
    Fx(Color(0xFFFFF1B0), 16, false), Fx(Color(0xFFC79BFF), 18, false), Fx(Color(0xFFFFD86B), 18, false), Fx(Color(0xFFFF6A2A), 22, true),
)
private val ART = intArrayOf(
    R.drawable.frame_rank_1, R.drawable.frame_rank_2, R.drawable.frame_rank_3, R.drawable.frame_rank_4,
    R.drawable.frame_rank_5, R.drawable.frame_rank_6, R.drawable.frame_rank_7, R.drawable.frame_rank_8,
)
/** Jari-jari lubang bingkai rank dibanding setengah lebar gambar (dihasilkan alat tools/frame_key.py dan make_frames.py). */
private fun holeOf(tier: Int) = FrameArt.hole[tier + 1] ?: .56f

/** Tingkat bingkai yang dipakai: "rank:N" memilih bingkai rank ke-N (1..8) yang sudah terlewat, selain itu mengikuti rank saat ini. */
internal fun effTier(frame: String, tier: Int): Int =
    (if (frame.startsWith("rank:")) frame.substring(5).toIntOrNull()?.minus(1) ?: tier else tier).coerceIn(0, 7)

/** Gambar bingkai di belakang avatar. Bingkai "rank" memakai lukisan per tingkat plus animasi kode; bingkai toko memakai cincin sapuan warna. */
@Composable
internal fun Modifier.frameRing(frame: String, rankColor: Color, tier: Int): Modifier {
    val d = Frames.def(frame, rankColor, tier)
    val shop = !frame.startsWith("rank") && frame in Frames.known
    val tr = effTier(frame, tier)
    val art = ImageBitmap.imageResource(ART[tr])
    val t by rememberInfiniteTransition(label = "frame").animateFloat(
        0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart), label = "t",
    )
    return drawBehind {
        val ctr = Offset(size.width / 2, size.height / 2)
        if (!shop) {
            val fx = FX[tr]
            val hole = size.minDimension / 2 - 4.5.dp.toPx()   // sedikit di bawah tepi avatar, supaya tidak ada celah
            val half = hole / holeOf(tr)
            val tau = (2 * PI).toFloat()
            // cahaya hangat berdenyut di belakang bingkai
            val pulse = .5f + .5f * sin(t * tau)
            drawCircle(
                Brush.radialGradient(listOf(fx.color.copy(alpha = .14f + .05f * pulse), Color.Transparent), ctr, half),
                radius = half, center = ctr,
            )
            // gambar bingkai, bernapas pelan
            val sc = 1f + .004f * sin(t * tau)
            val w = (half * 2 * sc).toInt()
            drawImage(art, dstOffset = IntOffset((ctr.x - w / 2f).toInt(), (ctr.y - w / 2f).toInt()), dstSize = IntSize(w, w), filterQuality = FilterQuality.Medium)
            // partikel
            for (i in 0 until fx.n) {
                val ph = (i * .618f) % 1f
                val a0 = i * 2.4f
                val fr = .30f + ((i * 7) % 10) / 10f * .62f
                val rr = hole + (half - hole) * fr
                val px: Float; val py: Float; val al: Float
                if (fx.rise) {
                    val p = (t + ph) % 1f
                    px = ctr.x + cos(a0) * rr + sin(p * tau * 2 + i) * 4.dp.toPx()
                    py = ctr.y + sin(a0) * rr - p * half * .22f
                    al = sin(p * PI.toFloat())
                } else {
                    val a = a0 + sin(t * tau + ph * tau) * .22f
                    px = ctr.x + cos(a) * rr; py = ctr.y + sin(a) * rr
                    val b = .5f + .5f * sin(t * tau * 2 + ph * tau)
                    al = b * b
                }
                val r = (2.2f + (i % 3)) .dp.toPx()
                drawCircle(Brush.radialGradient(listOf(fx.color.copy(alpha = al), Color.Transparent), Offset(px, py), r * 2.6f), radius = r * 2.6f, center = Offset(px, py))
                drawCircle(Color.White.copy(alpha = al * .9f), radius = r * .45f, center = Offset(px, py))
            }
            if (tr == 7) frameDragonFx(ctr, hole, half, t)
            return@drawBehind
        }
        val w = d.width.dp.toPx()
        val r = size.minDimension / 2 - w / 2
        if (d.glow) drawCircle(d.colors[0].copy(alpha = .28f), radius = r + w * .6f, center = ctr, style = Stroke(w * 1.8f))
        rotate(if (d.spin) t * 360f else 0f, ctr) {
            drawCircle(Brush.sweepGradient(d.colors, ctr), radius = r, center = ctr, style = Stroke(w))
        }
    }
}

/** Ruang tambahan di sekeliling avatar agar sayap/api/kristal bingkai rank tidak terpotong dan tidak menimpa teks di sebelahnya. */
internal fun frameMargin(frame: String, tier: Int, size: androidx.compose.ui.unit.Dp): androidx.compose.ui.unit.Dp {
    if (!frame.startsWith("rank")) return 0.dp
    val ext = size / 2 * (1f / holeOf(effTier(frame, tier)) - 1f) * .85f
    return ext
}
