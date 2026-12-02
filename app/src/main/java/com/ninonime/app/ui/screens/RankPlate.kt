package com.ninonime.app.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ninonime.app.R

/** Label nama rank: gambar papan per rank (dirender dari tools/render-labels, 640x160) dengan kilau yang menyapu pelan. Teks sudah ada di gambar. */
private val LABELS = intArrayOf(
    R.drawable.label_rank_1, R.drawable.label_rank_2, R.drawable.label_rank_3, R.drawable.label_rank_4,
    R.drawable.label_rank_5, R.drawable.label_rank_6, R.drawable.label_rank_7, R.drawable.label_rank_8,
)

@Composable
internal fun RankPlate(rank: String, tier: Int, modifier: Modifier = Modifier) {
    val img = ImageBitmap.imageResource(LABELS[tier.coerceIn(0, 7)])
    val t by rememberInfiniteTransition(label = "plate").animateFloat(0f, 1f, infiniteRepeatable(tween(3600, easing = LinearEasing), RepeatMode.Restart), label = "s")
    Canvas(modifier.height(40.dp).aspectRatio(4f)) {
        val w = size.width; val h = size.height
        drawIntoCanvas { c ->
            c.saveLayer(Rect(0f, 0f, w, h), Paint())
            drawImage(img, dstSize = IntSize(w.toInt(), h.toInt()), filterQuality = FilterQuality.Medium)
            val q = (t * 1.6f).coerceAtMost(1f).let { if (t * 1.6f > 1f) -1f else it }   // jeda sebentar setelah menyapu
            if (q >= 0f) {
                val x = -w * .2f + w * 1.4f * q
                drawRect(
                    Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = .5f), Color.Transparent), Offset(x - w * .08f, 0f), Offset(x + w * .08f, h * .5f)),
                    blendMode = BlendMode.SrcAtop,
                )
            }
            c.restore()
        }
    }
}
