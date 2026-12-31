package com.ninonime.app.ui.cover

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.coverKey
import com.ninonime.app.ui.common.rememberCardDecor
import com.ninonime.app.ui.common.sharedCover
import com.ninonime.app.ui.screens.DonghuaTag
import com.ninonime.app.ui.theme.Nn
import kotlin.math.roundToInt

/** Tamat: sampul di depan tumpukan episodenya, dengan perkiraan lama maratonnya. */
@Composable
internal fun StackCard(a: Anime, modifier: Modifier = Modifier, from: String = "end") {
    val open = LocalOpenAnime.current
    val key = coverKey(a.id, from)
    val decor = rememberCardDecor(key)
    Column(modifier.clickable { open(a, from) }, Arrangement.spacedBy(3.dp)) {
        Box(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            // dua lembar di belakang mengintip dari atas
            Sheet(.86f, 0f, .30f); Sheet(.93f, 6f, .55f)
            Box(Modifier.padding(top = 13.dp).fillMaxWidth().sharedCover(key).aspectRatio(COVER_RATIO).clip(CoverShape).background(Nn.S2)) {
                PosterImage(uprightCover(a), a.title, Modifier.fillMaxSize())
                if (a.category == ContentCategory.DONGHUA) DonghuaTag(8f, Modifier.align(Alignment.BottomEnd).padding(6.dp).graphicsLayer { alpha = decor.value })
            }
        }
        CoverTitle(a.title, lines = 1)
        Text(marathon(a), Modifier.padding(horizontal = 2.dp), fontSize = 11.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium, color = Nn.Ok, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Sheet(scale: Float, down: Float, strength: Float) = Box(
    Modifier.fillMaxWidth().aspectRatio(COVER_RATIO).graphicsLayer { transformOrigin = TransformOrigin(.5f, 0f); scaleX = scale; scaleY = .96f; translationY = down.dp.toPx() }
        .background(Nn.Bg, CoverShape).background(Nn.Ok.copy(alpha = strength), CoverShape),
)

/** "12 episode, ±5 jam": perkiraan 24 menit per episode. */
internal fun marathon(a: Anime, count: Int = a.eps ?: 0): String {
    val n = count
    if (n < 2 || a.type.equals("Movie", true)) return "Tamat"
    val hours = n * 24 / 60f
    return "$n eps, ±${if (hours < 1) "${n * 24} mnt" else "${hours.roundToInt()} jam"}"
}
