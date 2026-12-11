package com.ninonime.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Satu lapis ikon (viewBox 24): data path SVG, warna isi ([color], bila [bottom] ada → gradasi [color]→[bottom]; [diag] = miring, selain itu tegak
 * dari [y0] ke [y1]), transparansi, dan garis opsional ([stroke], tanpa isi).
 */
private class StatLayer(
    val d: String, val color: Long = 0, val bottom: Long? = null, val alpha: Float = 1f, val diag: Boolean = false,
    val y0: Float = 0f, val y1: Float = 24f, val stroke: Long? = null, val sw: Float = 2f,
)

/** Ikon statistik berwarna (digambar sendiri dari path SVG, bukan ikon garis): level = bintang, exp = bintang kilau, streak = api. */
private val STAT_ICONS: Map<String, List<StatLayer>> = mapOf(
    "level" to listOf(
        StatLayer("M12 2.5l2.9 6 6.6.9-4.8 4.6 1.2 6.5L12 17.4 6.1 20.5l1.2-6.5L2.5 9.4l6.6-.9z", 0xFFF5B83D),
        StatLayer("M12 2.5 9.1 8.5 2.5 9.4 7.3 14 12 12z", 0xFFFFFFFF, alpha = .38f),
        StatLayer("M12 2.5l2.9 6 6.6.9-4.8 4.6 1.2 6.5L12 17.4z", 0xFFC98A12, alpha = .35f),
    ),
    "exp" to listOf(
        StatLayer("M10 5c.7 4.4 2.8 7.2 7.8 8.8-5 1.6-7.1 4.4-7.8 8.8-.7-4.4-2.8-7.2-7.8-8.8C7.2 12.2 9.3 9.4 10 5z", 0xFFC4B5FD, 0xFF7C3AED, diag = true),
        StatLayer("M19 2c.3 1.7 1 2.5 2.7 3-1.7.5-2.4 1.3-2.7 3-.3-1.7-1-2.5-2.7-3 1.7-.5 2.4-1.3 2.7-3z", 0xFFC4B5FD),
    ),
    "join" to listOf(
        StatLayer("M5 4h14a2 2 0 0 1 2 2v13a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z", 0xFF5EEAD4, 0xFF059669),
        StatLayer("M3 6a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v3H3z", 0xFFFFFFFF, alpha = .32f),
        StatLayer("M8 2.5v3M16 2.5v3", stroke = 0xFF065F46, sw = 2f),
        StatLayer("M7.5 12.5h3v3h-3z M13.5 12.5h3v3h-3z", 0xFFFFFFFF, alpha = .85f),
    ),
    "streak" to listOf(
        StatLayer("M12.5 2c.4 3.1 2.3 4.7 3.9 6.6C18.1 10.6 19 12.4 19 14.5a7 7 0 0 1-14 0c0-2.2 1-4 2.4-5.4.2 1.4.9 2.4 1.9 2.9C9 8.3 10.3 4.4 12.5 2z", 0xFFFF7A2F),
        StatLayer("M12 21a3.6 3.6 0 0 1-3.6-3.6c0-1.7 1.1-2.7 2-3.7.4.9 1 1.3 1.6 1.5.2-1.1.7-2 1.4-2.7.9 1 2.2 2.2 2.2 4.9A3.6 3.6 0 0 1 12 21z", 0xFFFFC857),
    ),
)

@Composable
internal fun StatIcon(kind: String, size: Dp, modifier: Modifier = Modifier) {
    val vec = remember(kind) {
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
            for (l in STAT_ICONS[kind].orEmpty()) {
                val nodes = PathParser().parsePathString(l.d).toNodes()
                if (l.stroke != null) {
                    addPath(nodes, stroke = SolidColor(Color(l.stroke)), strokeLineWidth = l.sw, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
                } else {
                    val fill = when {
                        l.bottom == null -> SolidColor(Color(l.color))
                        l.diag -> Brush.linearGradient(listOf(Color(l.color), Color(l.bottom)), start = Offset(0f, 0f), end = Offset(24f, 24f))
                        else -> Brush.verticalGradient(listOf(Color(l.color), Color(l.bottom)), startY = l.y0, endY = l.y1)
                    }
                    addPath(nodes, fill = fill, fillAlpha = l.alpha)
                }
            }
        }.build()
    }
    Image(vec, contentDescription = null, modifier = modifier.size(size))
}
