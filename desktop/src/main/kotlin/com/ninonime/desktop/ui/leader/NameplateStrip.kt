package com.ninonime.desktop.ui.leader

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import com.ninonime.app.data.CosmeticItem
import com.ninonime.desktop.images.PlateTone
import com.ninonime.desktop.images.rememberMotion

/** Nameplate selebar baris: latarnya sewarna gambarnya, dan gambarnya rata kanan setinggi baris. [move] = ikut bergerak (saat didekati kursor). */
@Composable
internal fun NameplateStrip(item: CosmeticItem, modifier: Modifier, move: Boolean = false) {
    val still by rememberMotion(item.staticUrl, false)
    val live by rememberMotion(if (move) item.animatedUrl else "", move)
    var tone by remember(item.id) { mutableStateOf(PlateTone.cached(item)) }
    LaunchedEffect(item.id, still != null) { if (tone == null) still?.let { tone = PlateTone.of(item, it) } }
    val shades = remember(tone) { tone?.let(PlateTone::shades) }
    Box(modifier.then(if (shades != null) Modifier.background(Brush.horizontalGradient(shades)) else Modifier).clipToBounds()) {
        (if (move) live ?: still else still)?.let { Image(it, null, Modifier.fillMaxSize(), alignment = Alignment.CenterEnd, contentScale = ContentScale.FillHeight, filterQuality = FilterQuality.High) }
    }
}
