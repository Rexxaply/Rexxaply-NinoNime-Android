package com.ninonime.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private fun hexPath(cx: Float, cy: Float, r: Float): Path = Path().apply {
    for (i in 0 until 6) {
        val a = (PI / 180.0 * (60.0 * i - 90.0)).toFloat() // ujung runcing di atas
        val x = cx + r * cos(a); val y = cy + r * sin(a)
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun DrawScope.hex(r: Float, fill: Brush?, stroke: Brush?, sw: Float) {
    val p = hexPath(center.x, center.y, r)
    if (fill != null) drawPath(p, fill)
    if (stroke != null) drawPath(p, stroke, style = Stroke(sw, join = StrokeJoin.Round))
}

/**
 * Lencana level di sudut avatar: segi enam berborder ganda (gradasi warna rank, bevel dalam) berisi angka level.
 * Warnanya mengikuti tema rank v3 ([tierIdx] 0..7) supaya senada dengan bingkai rank di bawahnya.
 */
@Composable
internal fun LevelHex(level: Int, tierIdx: Int, size: Dp = 30.dp, modifier: Modifier = Modifier) {
    val t = RankTier.ALL[tierIdx.coerceIn(0, RankTier.ALL.size - 1)]
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val r = this.size.minDimension / 2f - 1.dp.toPx()
            val bw = 2.2.dp.toPx()
            // bayangan lembut + dasar gelap supaya tegas di atas foto
            hex(r + .8.dp.toPx(), SolidBrush(Color.Black.copy(alpha = .45f)), null, 0f)
            hex(r, Brush.verticalGradient(listOf(t.bgStart, t.bgEnd)), Brush.linearGradient(listOf(t.border1, t.border2, t.border1)), bw)
            // bevel dalam tipis
            hex(r - bw * 1.25f, null, SolidBrush(t.border1.copy(alpha = .35f)), .8.dp.toPx())
        }
        Text(
            "$level", color = t.textColor, fontSize = (size.value * (if (level >= 100) .30f else .38f)).sp, fontWeight = FontWeight.ExtraBold,
            maxLines = 1, softWrap = false,
        )
    }
}

private fun SolidBrush(c: Color): Brush = Brush.linearGradient(listOf(c, c))
