package com.ninonime.desktop.ui.talk

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.StickerConfig
import com.ninonime.desktop.images.edged
import com.ninonime.desktop.images.rememberMotion
import com.ninonime.desktop.theme.Nn

/** Stiker diam atau bergerak. Yang sudah dihapus pembuatnya diganti tulisan. */
@Composable
internal fun StickerArt(key: String, move: Boolean, modifier: Modifier) {
    val url = StickerConfig.url(key)
    val art by rememberMotion(url, move); val gone = rememberGone(url)
    Box(modifier, Alignment.Center) {
        val b = art
        if (b != null) Image(edged(b, FilterQuality.Medium), "Stiker", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        else if (gone) Text("Stiker tidak tersedia", fontSize = 12.sp, lineHeight = 16.sp, color = Nn.Mu, textAlign = TextAlign.Center)
    }
}
