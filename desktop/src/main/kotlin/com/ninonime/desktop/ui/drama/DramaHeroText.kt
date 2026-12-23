package com.ninonime.desktop.ui.drama

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.Glyph
import com.ninonime.desktop.ui.common.MainButton

/** Jenis, judul besar, keterangan, dua baris cerita, lalu tombolnya. Memudar saat halaman digulir. */
@Composable
internal fun BoxScope.DramaHeroText(a: Anime, height: Float, scrolled: () -> Float, onPlay: (Anime) -> Unit, onOpen: (Anime) -> Unit) {
    val m = LocalMetrics.current
    val side = !m.compact
    val corner = if (side) Alignment.BottomStart else Alignment.BottomCenter
    AnimatedContent(
        a, Modifier.align(corner).padding(horizontal = m.pad.dp).padding(bottom = (if (side) height * .07f else 34f).dp).width((if (side) (m.content * .52f).coerceIn(360f, 1100f) else m.content - 2 * m.pad).dp)
            .graphicsLayer { translationY = (scrolled() * .16f).dp.toPx(); alpha = (1f - scrolled() / (height * .62f)).coerceIn(0f, 1f) },
        contentAlignment = corner, contentKey = { it.id },
        transitionSpec = { (fadeIn(tween(420, 220)) + slideInVertically(tween(560, 160)) { it / 12 }) togetherWith fadeOut(tween(160)) using SizeTransform(clip = false) },
    ) { Words(it, height, onPlay, onOpen) }
}

@Composable
private fun Words(a: Anime, height: Float, onPlay: (Anime) -> Unit, onOpen: (Anime) -> Unit) {
    val m = LocalMetrics.current
    val side = !m.compact
    val size = if (!side) 29f else minOf(m.content * .046f, height * .115f).coerceIn(30f, 100f) * (if (a.title.length > 34) .74f else 1f)
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy((height * .02f).coerceIn(8f, 18f).dp), if (side) Alignment.Start else Alignment.CenterHorizontally) {
        Text(if (isFilm(a)) "FILM" else "SERIES", Modifier.background(Nn.Red, RoundedCornerShape(6.dp)).padding(horizontal = 11.dp, vertical = 4.dp), fontSize = (m.small - .5f).sp, letterSpacing = .8.sp, fontWeight = FontWeight.Bold)
        Text(
            a.title, fontSize = size.sp, lineHeight = (size * 1.08f).sp, letterSpacing = (-size * .012f).sp, fontWeight = FontWeight.Bold, textAlign = if (side) TextAlign.Start else TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.copy(lineBreak = LineBreak.Heading),
        )
        Facts(a)
        if (a.synopsis.isNotBlank()) Text(a.synopsis, fontSize = m.text.sp, lineHeight = (m.text * 1.55f).sp, color = Nn.Soft, textAlign = if (side) TextAlign.Start else TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(12.dp)) { MainButton("Tonton", icon = "play") { onPlay(a) }; GhostButton("Info") { onOpen(a) } }
    }
}

/** Skor berbintang, lalu tahun, lama atau jumlah season, dan genre, dipisahkan titik kecil. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Facts(a: Anime) {
    val m = LocalMetrics.current
    val rest = listOfNotNull(a.year?.takeIf { it > 0 }?.toString(), a.duration.takeIf { it.isNotBlank() }, a.genres.take(3).joinToString(", ").takeIf { it.isNotEmpty() })
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp, if (m.compact) Alignment.CenterHorizontally else Alignment.Start), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        a.score?.takeIf { it > 0 }?.let { s ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Glyph("star", Nn.Gold, (m.text * 1.15f).dp, Nn.Gold)
                Text("%.1f".format(java.util.Locale.ROOT, s), fontSize = m.text.sp, fontWeight = FontWeight.Bold)
            }
        }
        rest.forEachIndexed { i, t ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (i > 0 || (a.score ?: 0.0) > 0) Box(Modifier.size(4.dp).background(Nn.Tx.copy(alpha = .45f), CircleShape))
                Text(t, fontSize = m.text.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

internal fun isFilm(a: Anime) = a.type.contains("movie", true) || a.type.contains("film", true)
