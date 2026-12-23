package com.ninonime.desktop.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Look
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.DragRow
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.SectionTitle
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

private const val STACK = 3

/** Update Terbaru: daftar padat tiga baris, supaya banyak episode baru terlihat sekaligus. */
@Composable
fun LatestRow(items: List<Anime>, onOpen: (Anime) -> Unit, onAll: () -> Unit) {
    val m = LocalMetrics.current
    val look = Look.of("season")
    val columns = remember(items) { items.chunked(STACK).filter { it.size == STACK || items.size < STACK } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(look.title, look.icon, look.accent, onAll)
        DragRow(look.title, columns, m.tiles, { it.first().id }) { col, _ ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { col.forEach { a -> UpdateTile(a, look.accent) { onOpen(a) } } }
        }
    }
}

/** Satu judul yang baru update: sampul kecil, judul, nomor episode. Juga dipakai halaman "Lihat semua"-nya. */
@Composable
fun UpdateTile(a: Anime, accent: Color, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val over = src.hovered()
    val bg by animateColorAsState(if (over) Nn.S2 else Nn.S1.copy(alpha = .72f))
    val p by animateFloatAsState(if (over) 1f else 0f, spring(dampingRatio = .6f, stiffness = 400f))
    val h = (m.tiles.width * .26f).coerceIn(82f, 128f)
    val shape = RoundedCornerShape((m.radius * 1.1f).dp)
    Row(Modifier.fillMaxWidth().press(src, shape, onClick = onClick).background(bg).padding(8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Box(Modifier.size((h * 2 / 3).dp, h.dp).graphicsLayer { scaleX = 1 + .05f * p; scaleY = scaleX; rotationZ = -1.5f * p }.clip(RoundedCornerShape((m.radius * .7f).dp))) { Cover(a.cover, null, h * 2 / 3, Modifier.fillMaxSize()) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(a.title, fontSize = (m.small + .5f).sp, lineHeight = (m.small * 1.35f).sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(episodeText(a), fontSize = m.small.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
            val more = listOfNotNull("Donghua".takeIf { a.category == ContentCategory.DONGHUA }, a.genres.firstOrNull()).joinToString(", ")
            if (more.isNotEmpty()) Text(more, fontSize = (m.small - 1).sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(34.dp).graphicsLayer { alpha = p.coerceIn(0f, 1f); translationX = (1 - p) * 14.dp.toPx(); scaleX = .7f + .3f * p; scaleY = scaleX }.background(accent, CircleShape), Alignment.Center) {
            Ic("play", size = 15.dp, tint = Nn.Bg)
        }
    }
}

internal fun episodeText(a: Anime) = when { a.type.equals("Movie", true) -> "Film"; (a.eps ?: 0) > 0 -> "Episode ${a.eps}"; else -> a.type.ifBlank { "Baru" } }
