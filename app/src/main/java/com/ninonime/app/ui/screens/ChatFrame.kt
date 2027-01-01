package com.ninonime.app.ui.screens

import com.ninonime.app.ui.common.reduceMotion
import com.ninonime.app.ui.common.featBubble
import com.ninonime.app.data.BubbleFeat
import android.graphics.RectF
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

/**
 * Bubble chat bertema rank: isi gradien warna rank + lapisan partikel (menutup), bingkai 9-slice yang melar mengikuti panjang pesan,
 * dan ornamen tetap (permata di sisi, mahkota/tanduk/sayap) — semuanya WebP animasi di res/raw. [emph] = sorotan (disebut / dipilih).
 * Dipasang di Column pesan; ornamen boleh melewati tepi bubble sedikit, jadi jangan di-clip.
 */
@Composable
internal fun Modifier.chatFrame(tier: Int, emph: Color? = null): Modifier {
    BubbleFeat.of(tier)?.let { return featBubble(it, emph, !reduceMotion()) }
    val ti = tier.coerceIn(0, Sov.COUNT - 1)
    val th = Sov.theme[ti]
    val ctx = LocalContext.current
    val t = rememberFxTick()
    val fxOn = LocalFxOn.current
    return this.drawBehind {
        val r = 14.dp.toPx(); val k = K_DP.dp.toPx()
        // isi
        val top = th.c1.copy(alpha = if (ti < 3) .55f else .82f)
        drawRoundRect(Brush.verticalGradient(listOf(top, th.dark.copy(alpha = .96f))), cornerRadius = CornerRadius(r), size = size)
        if (fxTick(t, fxOn) >= 0 && Sov.supported) {
            val cv = ctx
            val fx = Sov.chatFxRes(ti).takeIf { it != 0 }?.let { Sov.load(cv, it, 560, 210) }
            val fr = Sov.load(cv, Sov.chatFrameRes(ti), 560, 210)
            val orn = Sov.chatOrnRes(ti).takeIf { it != 0 }?.let { Sov.load(cv, it, 560, 210) }
            drawIntoCanvas { c ->
                val n = c.nativeCanvas
                val bub = RectF(0f, 0f, size.width, size.height)
                if (fx != null) Sov.cover(n, fx, bub)
                if (fr != null) Sov.nineSlice(n, fr, RectF(-Sov.PX * k, -Sov.PY * k, size.width + Sov.PX * k, size.height + (Sov.CH_H - Sov.PY - Sov.PH) * k), k)
                if (orn != null) {
                    val cy = size.height / 2
                    // permata/sayap kiri & kanan di tengah sisi, mahkota/tanduk di tengah atas — ukuran tetap
                    Sov.crop(n, orn, 0f, Sov.PY + Sov.PH / 2 - 62f, 130f, Sov.PY + Sov.PH / 2 + 62f, Sov.PX, Sov.PY + Sov.PH / 2, 0f, cy, k)
                    Sov.crop(n, orn, Sov.PX + Sov.PW - 74f, Sov.PY + Sov.PH / 2 - 62f, Sov.CH_W, Sov.PY + Sov.PH / 2 + 62f, Sov.PX + Sov.PW, Sov.PY + Sov.PH / 2, size.width, cy, k)
                    Sov.crop(n, orn, Sov.CH_W / 2 - 90f, 0f, Sov.CH_W / 2 + 90f, Sov.PY + 40f, Sov.CH_W / 2, Sov.PY, size.width / 2, 0f, k)
                }
            }
        } else {
            drawRoundRect(th.c2.copy(alpha = .6f), cornerRadius = CornerRadius(r), size = size, style = Stroke(1.dp.toPx()))
        }
        if (emph != null) drawRoundRect(emph, cornerRadius = CornerRadius(r), size = size, style = Stroke(1.5.dp.toPx()))
    }
}

private const val K_DP = 0.36f
