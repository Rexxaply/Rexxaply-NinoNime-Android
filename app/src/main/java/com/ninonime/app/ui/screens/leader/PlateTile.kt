package com.ninonime.app.ui.screens.leader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ninonime.app.data.CosmeticItem
import com.ninonime.app.ui.screens.rememberPlateTint

/** Rasio aset nameplate (448×84). */
internal const val PLATE_ASPECT = 448f / 84f

/**
 * Kotak tiga besar di kartu Beranda: warnanya mengikuti nameplate pemakainya dan gambarnya utuh di pojok kanan bawah setinggi [art],
 * memudar ke atas supaya menyatu. Tanpa nameplate = warna medali [medal].
 */
@Composable
internal fun PlateTile(plate: CosmeticItem?, medal: Color, art: Dp, radius: Dp, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(radius)
    val tint = plate?.let { rememberPlateTint(it) }
    val back = remember(tint, medal) {
        if (tint == null) Brush.verticalGradient(listOf(medal.copy(alpha = .24f), medal.copy(alpha = .08f)))
        else {
            val hsv = FloatArray(3); android.graphics.Color.colorToHSV(tint.toArgb(), hsv)
            val s = (hsv[1] * 1.05f).coerceAtMost(1f)
            Brush.verticalGradient(listOf(Color.hsv(hsv[0], s * .78f, .36f), Color.hsv(hsv[0], s * .85f, .18f)))
        }
    }
    Box(modifier) {
        // hanya latarnya yang dipotong sudut membulat; bingkai foto (sayap, api) boleh keluar sedikit
        Box(Modifier.matchParentSize().clip(shape).background(back)) {
            if (plate != null) AsyncImage(
                plate.staticUrl, null,
                Modifier.fillMaxSize().wrapContentSize(Alignment.BottomEnd, unbounded = true).size(art * PLATE_ASPECT, art)
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent { drawContent(); drawRect(Brush.verticalGradient(0f to Color.Transparent, .3f to Color.Black), blendMode = BlendMode.DstIn) },
                contentScale = ContentScale.Crop, alignment = Alignment.CenterEnd,
            )
        }
        Box(Modifier.matchParentSize().border(1.5.dp, medal.copy(alpha = .85f), shape))
        content()
    }
}
