package com.ninonime.desktop.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.layout.ShowcaseLayout
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.MainButton
import com.ninonime.desktop.ui.common.SoftBackdrop
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import kotlinx.coroutines.delay

/** Etalase: sorot salah satu sampul di kanan, dan panel besar di kiri langsung menceritakannya. Klik untuk membuka Info. */
@Composable
fun DonghuaShowcase(items: List<Anime>, accent: Color, onOpen: (Anime) -> Unit) {
    val m = LocalMetrics.current
    val l = remember(m, items.size) { ShowcaseLayout(m, items.size) }
    if (!l.fits) { PosterRow("Donghua", items, onOpen); return }
    var pick by rememberSaveable { mutableIntStateOf(0) }
    val now = pick.coerceAtMost(l.shown - 1)
    Row(Modifier.padding(horizontal = m.pad.dp).height(l.height.dp)) {
        Stage(items[now], accent, l) { onOpen(items[now]) }
        Column(Modifier.padding(start = l.gap.dp), verticalArrangement = Arrangement.spacedBy(l.gap.dp)) {
            items.take(l.shown).withIndex().chunked(l.columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(l.gap.dp)) { row.forEach { (i, a) -> Thumb(a, i == now, accent, l, { pick = i }) { onOpen(a) } } }
            }
        }
    }
}

@Composable
private fun Stage(a: Anime, accent: Color, l: ShowcaseLayout, onOpen: () -> Unit) {
    val m = LocalMetrics.current
    val shape = RoundedCornerShape((m.radius * 1.5f).dp)
    AnimatedContent(a, Modifier.width(l.left.dp).fillMaxHeight().clip(shape).background(Nn.S1), contentKey = { it.id }, transitionSpec = {
        (fadeIn(tween(380)) + scaleIn(tween(620), 1.05f)) togetherWith fadeOut(tween(260)) using SizeTransform(clip = true)
    }) { d ->
        Box(Modifier.fillMaxSize()) {
            SoftBackdrop(d.cover, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Nn.Bg.copy(alpha = .35f), Nn.Bg.copy(alpha = .86f)))))
            Box(Modifier.fillMaxSize().border(1.dp, accent.copy(alpha = .28f), shape))
            val pad = l.height * .06f
            Row(Modifier.fillMaxSize().padding(pad.dp), Arrangement.spacedBy((pad * 1.2f).dp), Alignment.CenterVertically) {
                val h = l.height - 2 * pad
                if (l.left > h * 1.25f) Box(Modifier.fillMaxHeight().aspectRatio(2f / 3f).clip(RoundedCornerShape(m.radius.dp))) { Cover(d.cover, null, h * 2 / 3, Modifier.fillMaxSize()) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(d.title, fontSize = (m.h2 * 1.1f).sp, lineHeight = (m.h2 * 1.3f).sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(episodeText(d), fontSize = m.small.sp, fontWeight = FontWeight.Bold, color = accent)
                    if (d.synopsis.isNotBlank()) Text(d.synopsis, Modifier.weight(1f, fill = false), fontSize = m.small.sp, lineHeight = (m.small * 1.55f).sp, color = Nn.Soft, maxLines = 5, overflow = TextOverflow.Ellipsis)
                    MainButton("Buka", icon = "play", onClick = onOpen)
                }
            }
        }
    }
}

@Composable
private fun Thumb(a: Anime, on: Boolean, accent: Color, l: ShowcaseLayout, onPick: () -> Unit, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val over = src.hovered()
    // sedikit jeda supaya panelnya tidak berkedip saat kursor hanya melintas
    LaunchedEffect(over) { if (over) { delay(130); onPick() } }
    val p by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = .6f, stiffness = 380f))
    val shape = RoundedCornerShape(m.radius.dp)
    Box(Modifier.size(l.thumbW.dp, l.thumbH.dp).graphicsLayer { scaleX = 1f + .035f * p; scaleY = scaleX; alpha = .62f + .38f * p.coerceIn(0f, 1f) }.press(src, shape, onClick = onClick)) {
        Cover(a.cover, a.title, l.thumbW, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().border((2.5f * p.coerceIn(0f, 1f)).dp, accent.copy(alpha = p.coerceIn(0f, 1f)), shape))
    }
}
