package com.ninonime.app.ui.cover

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.WatchEntry
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.coverKey
import com.ninonime.app.ui.common.sharedCover
import com.ninonime.app.ui.theme.Nn

/** Terakhir Ditonton: sampul utuh di kiri, versi buramnya jadi latar, lalu episode dan sisa waktunya. */
@Composable
internal fun ContinueCard(e: WatchEntry, modifier: Modifier = Modifier, from: String = "last") {
    val open = LocalOpenAnime.current
    val cover = watchCover(e)
    Box(modifier.height(124.dp).clip(RoundedCornerShape(16.dp)).background(Nn.S1).clickable { open(e.anime, from) }) {
        SoftCover(cover, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Nn.Bg.copy(alpha = .62f)))
        Row(Modifier.fillMaxSize().padding(10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Box(Modifier.fillMaxHeight().sharedCover(coverKey(e.animeId, from)).aspectRatio(COVER_RATIO).clip(RoundedCornerShape(10.dp)).background(Nn.S2)) { PosterImage(cover, e.title, Modifier.fillMaxSize()) }
            Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) {
                Text(e.title, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(EpCode.label(e.category, e.episode) + remaining(e), fontSize = 12.sp, color = Nn.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (e.durMs > 0) Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = .25f))) {
                    Box(Modifier.fillMaxWidth(e.progress.coerceIn(.03f, 1f)).fillMaxHeight().background(Nn.Red))
                }
            }
        }
    }
}

/** ", sisa 12 menit"; kosong bila belum diketahui atau hampir selesai. */
private fun remaining(e: WatchEntry): String = ((e.durMs - e.posMs) / 60_000).takeIf { e.durMs > 0 && it > 0 }?.let { ", sisa $it menit" }.orEmpty()
