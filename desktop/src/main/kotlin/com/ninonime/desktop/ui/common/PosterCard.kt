package com.ninonime.desktop.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.fmtScore
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn

/** Kartu sampul 2:3 dengan judul di bawahnya; dipakai semua baris dan hasil pencarian. */
@Composable
fun PosterCard(a: Anime, width: Float, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(m.radius.dp)
    Column(modifier.fillMaxWidth().press(src, titled(m.radius), onClick = onClick), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).tilt(shape)) {
            Cover(coverOf(a), null, width, Modifier.fillMaxSize())
            PlayMark(src.hovered())
            val badge = PosterText.badge(a)
            if (badge.isNotEmpty()) Badge(badge, Modifier.align(Alignment.TopStart).padding(7.dp))
        }
        Text(a.title, Modifier.padding(horizontal = 2.dp), fontSize = m.small.sp, lineHeight = (m.small * 1.35f).sp, fontWeight = FontWeight.Bold,
            color = if (src.hovered()) Nn.RedT else Nn.Tx, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Badge(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier.background(Nn.Bg.copy(alpha = .86f), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
    fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, maxLines = 1,
)

object PosterText {
    /** "Ep 9", "Film", atau skor: satu keterangan saja per kartu. */
    fun badge(a: Anime): String = when {
        a.type.equals("Movie", true) -> "Film"
        a.eps != null && a.eps > 0 && a.category.name != "DRAMA" -> "Ep ${a.eps}"
        else -> fmtScore(a.score)
    }
}
