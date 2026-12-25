package com.ninonime.app.ui.cover

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.ninonime.app.data.EpSummary
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

private val Teal = Color(0xFF4FD1C5)
internal val SHOWCASE_H = 286.dp
private val GAP = 12.dp

/** Donghua di tablet miring: ketuk salah satu sampul di kanan, dan panel besar di kiri langsung menceritakannya. Ketuk panelnya = buka Info. */
@Composable
internal fun Showcase(items: List<Anime>, eps: Map<Int, EpSummary?>, from: String = "donghua") = BoxWithConstraints(Modifier.fillMaxWidth().height(SHOWCASE_H)) {
    val open = LocalOpenAnime.current
    var pick by rememberSaveable { mutableIntStateOf(0) }
    val thumbH = (SHOWCASE_H - GAP) / 2; val thumbW = thumbH * COVER_RATIO
    val cols = ((maxWidth * .46f + GAP) / (thumbW + GAP)).toInt().coerceIn(2, maxOf(2, (items.size + 1) / 2))
    val shown = items.take(cols * 2)
    val now = shown[pick.coerceIn(0, shown.lastIndex)]
    Row(Modifier.fillMaxSize(), Arrangement.spacedBy(GAP)) {
        Stage(now, eps[now.id], Modifier.weight(1f)) { open(now, from) }
        Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
            shown.withIndex().chunked(cols).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                    row.forEach { (i, a) ->
                        val on by animateFloatAsState(if (a.id == now.id) 1f else 0f, spring(dampingRatio = .7f, stiffness = 380f), label = "pilih")
                        Box(
                            Modifier.size(thumbW, thumbH).graphicsLayer { alpha = .6f + .4f * on.coerceIn(0f, 1f) }.clip(CoverShape).background(Nn.S2)
                                .clickable(onClickLabel = a.title) { if (a.id == now.id) open(a, from) else pick = i },
                        ) {
                            PosterImage(uprightCover(a), a.title, Modifier.fillMaxSize())
                            Box(Modifier.fillMaxSize().border(2.5.dp, Teal.copy(alpha = on.coerceIn(0f, 1f)), CoverShape))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Stage(a: Anime, ep: EpSummary?, modifier: Modifier, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    AnimatedContent(a, modifier.fillMaxHeight().clip(shape).background(Nn.S1).clickable(onClick = onOpen), contentKey = { it.id }, transitionSpec = { fadeIn(tween(320)) togetherWith fadeOut(tween(220)) }, label = "etalase") { d ->
        Box(Modifier.fillMaxSize()) {
            val cover = uprightCover(d)
            SoftCover(cover, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Nn.Bg.copy(alpha = .38f), Nn.Bg.copy(alpha = .86f)))))
            Box(Modifier.fillMaxSize().border(1.dp, Teal.copy(alpha = .28f), shape))
            Row(Modifier.fillMaxSize().padding(16.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
                Box(Modifier.fillMaxHeight().aspectRatio(COVER_RATIO).clip(CoverShape).background(Nn.S2)) { PosterImage(cover, d.title, Modifier.fillMaxSize()) }
                Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                    Text(d.title, fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    val n = ep?.rows?.firstOrNull()?.n ?: d.eps ?: 0
                    Text(if (d.type.equals("Movie", true)) "Film" else if (n > 0) "Episode $n" else d.type.ifBlank { "Baru" }, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Teal)
                    if (d.synopsis.isNotBlank()) Text(d.synopsis, Modifier.weight(1f, fill = false), fontSize = 12.5.sp, lineHeight = 18.sp, color = Nn.Soft, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    Row(Modifier.clip(RoundedCornerShape(12.dp)).background(Nn.Red).padding(horizontal = 18.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Icon(NnIcons.get("play", 2.2f), null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Text("Buka", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}
