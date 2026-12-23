package com.ninonime.desktop.ui.account

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import com.ninonime.app.data.CosmeticItem
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.images.rememberMotion
import com.ninonime.desktop.theme.Nn

/** Nameplate sebagai latar: gambarnya rata kanan dengan perbandingan aslinya, sisi kirinya gelap untuk tulisan. */
@Composable
internal fun Plate(item: CosmeticItem, modifier: Modifier = Modifier, move: Boolean = Looks.moving) {
    val art by rememberMotion(if (move) item.animatedUrl else item.staticUrl, move)
    Box(modifier.clipToBounds(), Alignment.CenterEnd) {
        art?.let { Image(it, null, Modifier.fillMaxSize(), alignment = Alignment.CenterEnd, contentScale = ContentScale.FillHeight, filterQuality = FilterQuality.High) }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Nn.S1, .45f to Nn.S1.copy(alpha = .8f), 1f to Color.Transparent)))
    }
}

/** Tinggi efek profil dibanding lebarnya. */
internal const val EFFECT_TALL = 880f / 450f

/** Efek profil di atas kartu: pembukanya diputar sekali, lalu bagian utamanya berulang. */
@Composable
internal fun Effect(item: CosmeticItem, modifier: Modifier = Modifier, move: Boolean = Looks.moving) {
    val intro = item.introUrl
    var opened by remember(item.id, move) { mutableStateOf(intro == null || !move) }
    val art by rememberMotion(if (!opened && intro != null) intro else if (move) item.animatedUrl else item.staticUrl, move, once = !opened) { opened = true }
    Box(modifier.clipToBounds()) { art?.let { Image(it, null, Modifier.fillMaxSize(), alignment = Alignment.TopCenter, contentScale = ContentScale.FillWidth, filterQuality = FilterQuality.High) } }
}
