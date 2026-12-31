package com.ninonime.app.ui.screens.leader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.ninonime.app.ui.screens.LocalFxOn
import com.ninonime.app.ui.screens.fxTick
import com.ninonime.app.ui.screens.rememberFxTick
import kotlin.math.cos
import kotlin.math.sin

/* Hiasan latar halaman Level & Rank. Semuanya digambar sendiri dan bergerak pelan; bentuk yang tetap dibuat sekali per ukuran, bukan tiap bingkai.
   Berkas ini dan Spotlight.kt juga dipakai PC (bersama.txt), jadi tidak boleh memakai apa pun yang hanya ada di Android. */

private val GOLD_LIGHT = Color(0xFFFFE08A)
private val GOLD = Color(0xFFF2B33D)
private val ICE = Color(0xFF7DE8F5)
private val SILVER = Color(0xFFC9D2E3)

/** Titik di sudut [deg] (0 = bawah, 90 = kanan, 180 = atas) berjarak [r] dari [c]. */
private fun at(c: Offset, r: Float, deg: Float): Offset { val a = Math.toRadians(deg.toDouble()).toFloat(); return Offset(c.x + r * sin(a), c.y + r * cos(a)) }

/** Sehelai daun runcing dari [p], menghadap [deg]. */
private fun Path.leaf(p: Offset, deg: Float, length: Float) {
    val tip = at(p, length, deg); val left = at(p, length * .52f, deg - 34f); val right = at(p, length * .52f, deg + 34f)
    moveTo(p.x, p.y); quadraticTo(left.x, left.y, tip.x, tip.y); quadraticTo(right.x, right.y, p.x, p.y); close()
}

/** Hiasan di belakang foto juara 1, menjulur keluar dari kotaknya: pancaran cahaya yang berputar pelan, cincin titik, dan dua rangkaian daun emas. */
@Composable
internal fun Modifier.halo(): Modifier {
    val tick = rememberFxTick(); val fxOn = LocalFxOn.current
    return drawWithCache {
        val c = Offset(size.width / 2, size.height / 2); val r = size.minDimension / 2
        val rays = Path().apply {
            for (i in 0 until 20) {
                val a = i * 18f; val half = if (i % 2 == 0) 3.4f else 1.6f; val far = r * (if (i % 2 == 0) 3f else 2.5f)
                val p = listOf(at(c, r, a - half), at(c, far, a - half), at(c, far, a + half), at(c, r, a + half))
                moveTo(p[0].x, p[0].y); for (q in p.drop(1)) lineTo(q.x, q.y); close()
            }
        }
        val rayInk = Brush.radialGradient(.33f to ICE.copy(alpha = .30f), .7f to ICE.copy(alpha = .09f), 1f to Color.Transparent, center = c, radius = r * 3f)
        val leaves = Path().apply {
            for (side in listOf(-1f, 1f)) for (i in 0..7) {
                // dari dekat bawah naik ke dekat atas, makin ke ujung makin kecil
                val deg = 30f + i * 15.5f; val p = at(c, r * 1.46f, side * deg); val len = r * (.34f - i * .014f)
                leaf(p, side * (deg + 90f - 34f), len); leaf(p, side * (deg + 90f + 34f), len)
            }
        }
        val leafInk = Brush.verticalGradient(listOf(GOLD_LIGHT.copy(alpha = .85f), GOLD.copy(alpha = .55f)), c.y - r * 1.6f, c.y + r * 1.6f)
        onDrawBehind {
            val t = fxTick(tick, fxOn) * .04f
            rotate(t * 2.2f % 360f, c) { drawPath(rays, rayInk) }
            for (i in 0 until 40) {
                val deg = (i * 9f + t * 1.4f) % 360f
                // memudar sebelum lewat di belakang nama dan label ranknya
                val show = ((minOf(deg, 360f - deg) - 50f) / 22f).coerceIn(0f, 1f)
                if (show == 0f) continue
                val p = at(c, r * 1.98f, deg)
                if (i % 5 == 0) gem(p, 2.6.dp.toPx(), GOLD_LIGHT.copy(alpha = .7f * show)) else drawCircle(ICE.copy(alpha = .38f * show), .9.dp.toPx(), p)
            }
            drawPath(leaves, leafInk)
        }
    }
}

private fun DrawScope.gem(p: Offset, r: Float, color: Color) = drawPath(Path().apply { moveTo(p.x, p.y - r * 1.35f); lineTo(p.x + r, p.y); lineTo(p.x, p.y + r * 1.35f); lineTo(p.x - r, p.y); close() }, color)

private class Hang(val x: Float, val length: Float, val r: Float, val phase: Float, val color: Color)
private val HANGS = listOf(
    Hang(.055f, .315f, 5f, .0f, GOLD), Hang(.145f, .235f, 3.6f, 1.7f, ICE), Hang(.240f, .285f, 4.2f, 3.1f, SILVER),
    Hang(.760f, .245f, 4.2f, 4.4f, ICE), Hang(.855f, .320f, 5f, 2.3f, GOLD), Hang(.945f, .255f, 3.6f, .9f, SILVER),
)

/** Permata yang menggantung dari tepi atas di kiri dan kanan panggung, berayun sangat pelan. [t] = detik; 0 = diam. */
internal fun DrawScope.hangings(t: Float) {
    for (h in HANGS) {
        val x = size.width * h.x + sin(t * .8f + h.phase) * 2.5.dp.toPx(); val y = size.height * h.length; val r = h.r.dp.toPx()
        val top = Offset(size.width * h.x, 0f); val p = Offset(x, y)
        drawLine(Brush.verticalGradient(listOf(Color.Transparent, h.color.copy(alpha = .55f)), 0f, y), top, p, 1.dp.toPx())
        for (k in listOf(.62f, .80f)) drawCircle(h.color.copy(alpha = .65f), 1.4.dp.toPx(), Offset(top.x + (p.x - top.x) * k, y * k))
        drawCircle(Brush.radialGradient(listOf(h.color.copy(alpha = .34f), Color.Transparent), p, r * 3.4f), r * 3.4f, p)
        gem(p, r, h.color)
        gem(Offset(p.x - r * .16f, p.y - r * .22f), r * .5f, Color.White.copy(alpha = .55f))
    }
}

/** Lengkung cahaya di bawah foto, memudar di kedua ujungnya. */
@Composable
internal fun Arc(c: Color) = Box(
    Modifier.fillMaxWidth().height(17.dp).drawBehind {
        val w = size.width; val h = size.height * .6f
        val fade = Brush.horizontalGradient(0f to Color.Transparent, .5f to c, 1f to Color.Transparent)
        val line = Path().apply { moveTo(0f, h); quadraticTo(w / 2, -h * .8f, w, h) }
        drawPath(line, fade, alpha = .22f, style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
        drawPath(line, fade, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    },
)
