package com.ninonime.desktop.ui.detail

import com.ninonime.app.ui.common.LocalPageTone
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.RelatedAnime
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.MovingCover
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

private val MAIN = setOf("Prequel", "Sequel", "Parent story")
private val NAMES = mapOf("Prequel" to "Sebelumnya", "Sequel" to "Lanjutannya", "Parent story" to "Cerita utama", "Side story" to "Cerita sampingan", "Alternative version" to "Versi lain", "Summary" to "Rangkuman", "Character" to "Tokoh yang sama", "Other" to "Lainnya")

/** Manga asalnya, lalu semua anime yang terkait. */
internal fun LazyListScope.seasonTab(more: DetailMore, pane: DetailPane, act: DetailActions) {
    val manga = more.manga
    if (manga != null) item("season-manga") { pane.Room { Box(Modifier.padding(horizontal = LocalMetrics.current.pad.dp).widthIn(max = 520.dp)) { MangaCard(manga, onClick = act.manga) } } }
    if (pieceState("season", more.relations, "Tidak ada season atau anime lain yang terkait.", more.relations.items.isEmpty(), pane) { act.reload(InfoTab.SEASON) }) return
    grid("season", more.relations.items, columns(pane.m, 360f), pane) { r, m -> RelationCard(r, r.id == more.opening, m) { if (more.opening == 0) act.related(r) } }
}

@Composable
private fun RelationCard(r: RelatedAnime, busy: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val near by animateFloatAsState(if (src.hovered()) 1.05f else 1f)
    Box(modifier.height(148.dp).press(src, RoundedCornerShape((m.radius * 1.1f).dp), onClick = onClick).background(LocalPageTone.current.card)) {
        val art = r.banner.ifEmpty { r.cover }
        if (art.isNotEmpty()) MovingCover(art, 560f, false, Modifier.fillMaxSize().graphicsLayer { scaleX = near; scaleY = near })
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Nn.Bg.copy(alpha = .95f), .6f to Nn.Bg.copy(alpha = .72f), 1f to Nn.Bg.copy(alpha = .15f))))
        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(.82f).padding(horizontal = 18.dp), Arrangement.spacedBy(7.dp)) {
            Text(
                NAMES[r.relation] ?: r.relation.ifEmpty { "Terkait" }, Modifier.background(if (r.relation in MAIN) Nn.Red else Color.Black.copy(alpha = .55f), RoundedCornerShape(20.dp)).padding(horizontal = 11.dp, vertical = 4.dp),
                fontSize = (m.small - 1).sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1,
            )
            Text(r.title.ifEmpty { "Tanpa judul" }, fontSize = (m.small + 2).sp, lineHeight = (m.small * 1.5f).sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (r.meta.isNotEmpty()) Text(r.meta, fontSize = (m.small - 1).sp, color = Nn.Soft, maxLines = 1)
        }
        if (busy) CircularProgressIndicator(Modifier.align(Alignment.CenterEnd).padding(end = 18.dp).size(24.dp), Color.White, 2.dp)
    }
}
