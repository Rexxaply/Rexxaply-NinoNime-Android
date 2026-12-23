package com.ninonime.desktop.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.layout.Metrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.PlayMark
import com.ninonime.desktop.ui.common.SoftBackdrop
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Tinggi kartu biasa; kartu [UpdateFeature] setinggi dua kartu ini. */
internal fun updateHeight(m: Metrics) = (m.updates.width * .47f).coerceIn(150f, 250f)

/** Judul yang baru update: nomor episodenya besar di kiri, sampul utuh di kanan, dan warna kartunya diambil dari sampul itu. */
@Composable
fun UpdateCard(a: Anime, accent: Color, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val h = updateHeight(m); val coverH = h - 24; val coverW = coverH * 2 / 3
    UpdateFrame(a, Modifier.height(h.dp), onClick) { over, p ->
        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth().padding(start = 18.dp, end = (coverW + 26).dp), Arrangement.spacedBy(4.dp)) {
            EpisodeMark(a, accent, h * .27f)
            Text(a.title, Modifier.padding(top = 2.dp), fontSize = (m.small + 2).sp, lineHeight = (m.small * 1.5f).sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Kind(a)
        }
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).size(coverW.dp, coverH.dp).graphicsLayer { scaleX = 1 + .04f * p(); scaleY = scaleX }.clip(RoundedCornerShape((m.radius * .8f).dp))) {
            Cover(a.cover, null, coverW, Modifier.fillMaxSize()); PlayMark(over, 44f, accent)
        }
    }
}

/** Kartu pertama di Beranda: yang paling baru, setinggi dua kartu. */
@Composable
fun UpdateFeature(a: Anime, accent: Color, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val h = updateHeight(m) * 2 + m.gap; val coverH = h * .66f; val coverW = coverH * 2 / 3
    UpdateFrame(a, Modifier.height(h.dp), onClick) { over, p ->
        Column(Modifier.align(Alignment.TopStart).padding(start = 22.dp, top = 24.dp).width((m.updates.width - coverW - 50).coerceAtLeast(60f).dp), Arrangement.spacedBy(6.dp)) {
            Text("Paling baru", fontSize = m.small.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
            EpisodeMark(a, Nn.Tx, h * .19f)
        }
        Box(Modifier.align(Alignment.TopEnd).padding(end = 18.dp, top = 18.dp).size(coverW.dp, coverH.dp).graphicsLayer { scaleX = 1 + .03f * p(); scaleY = scaleX }.clip(RoundedCornerShape(m.radius.dp))) {
            Cover(a.cover, null, coverW, Modifier.fillMaxSize()); PlayMark(over, 60f, accent)
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 22.dp, vertical = 18.dp), Arrangement.spacedBy(4.dp)) {
            Text(a.title, fontSize = (m.h2 * .92f).sp, lineHeight = (m.h2 * 1.2f).sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Kind(a)
        }
    }
}

@Composable
private fun UpdateFrame(a: Anime, modifier: Modifier, onClick: () -> Unit, content: @Composable BoxScope.(Boolean, () -> Float) -> Unit) {
    val src = remember { MutableInteractionSource() }
    val over = src.hovered()
    val p = animateFloatAsState(if (over) 1f else 0f, spring(dampingRatio = .6f, stiffness = 360f))
    Box(Modifier.fillMaxWidth().then(modifier).press(src, RoundedCornerShape((LocalMetrics.current.radius * 1.3f).dp), onClick = onClick).background(Nn.S1)) {
        SoftBackdrop(a.cover, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.25f; scaleY = 1.25f; alpha = .8f + .2f * p.value })
        // sisi tulisan paling gelap supaya judulnya terbaca di atas sampul seterang apa pun
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Nn.Bg.copy(alpha = .90f), Nn.Bg.copy(alpha = .72f), Nn.Bg.copy(alpha = .38f)))))
        content(over) { p.value }
    }
}

/** Nomor episode sebesar [size]; film dan yang belum bernomor memakai kata. */
@Composable
private fun EpisodeMark(a: Anime, color: Color, size: Float) {
    val n = a.eps?.takeIf { it > 0 && !a.type.equals("Movie", true) }
    val text = n?.toString() ?: if (a.type.equals("Movie", true)) "Film" else "Baru"
    val fit = if (text.length > 3) size * .72f else size
    Column {
        if (n != null) Text("Episode", fontSize = LocalMetrics.current.small.sp, fontWeight = FontWeight.Bold, color = Nn.Soft, maxLines = 1)
        Text(text, Modifier.offset(x = (-2).dp), fontSize = fit.sp, lineHeight = (fit * 1.05f).sp, letterSpacing = (-fit * .03f).sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun Kind(a: Anime) {
    val text = listOfNotNull("Donghua".takeIf { a.category == ContentCategory.DONGHUA }, a.genres.firstOrNull()).joinToString(", ")
    if (text.isNotEmpty()) Text(text, fontSize = (LocalMetrics.current.small - .5f).sp, color = Nn.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

internal fun episodeText(a: Anime) = when { a.type.equals("Movie", true) -> "Film"; (a.eps ?: 0) > 0 -> "Episode ${a.eps}"; else -> a.type.ifBlank { "Baru" } }
