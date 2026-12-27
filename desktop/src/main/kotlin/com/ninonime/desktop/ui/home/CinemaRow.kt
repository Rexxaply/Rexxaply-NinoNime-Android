package com.ninonime.desktop.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.fmtScore
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.DragRow
import com.ninonime.desktop.ui.common.PlayMark
import com.ninonime.desktop.ui.common.SoftBackdrop
import com.ninonime.desktop.ui.common.coverOf
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.common.tilt

/** Drama & Film: layar lebar 16:9 di atas pita film; lubang pitanya ikut berjalan saat barisnya digeser. */
@Composable
fun CinemaRow(name: String, items: List<Anime>, accent: Color, onOpen: (Anime) -> Unit) {
    val m = LocalMetrics.current
    val fit = m.screens
    val list = rememberLazyListState()
    Box(Modifier.fillMaxWidth().filmStrip(accent, list, fit.width + m.gap).padding(vertical = 30.dp)) {
        DragRow(name, items, fit, { it.id }, list = list) { a, _ -> ScreenCard(a, fit.width, accent) { onOpen(a) } }
    }
}

private fun Modifier.filmStrip(accent: Color, list: LazyListState, card: Float) = drawBehind {
    drawRect(Brush.horizontalGradient(listOf(Color(0xFF161226), Color(0xFF1D1733), Color(0xFF161226))))
    drawRect(accent.copy(alpha = .22f), size = Size(size.width, 1.dp.toPx()))
    drawRect(accent.copy(alpha = .22f), Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx()))
    val hole = Size(16.dp.toPx(), 9.dp.toPx()); val step = 30.dp.toPx()
    val moved = (list.firstVisibleItemIndex * card.dp.toPx() + list.firstVisibleItemScrollOffset) % step
    var x = -moved
    while (x < size.width) {
        drawRoundRect(Nn.Bg, Offset(x, 10.dp.toPx()), hole, CornerRadius(3.dp.toPx()))
        drawRoundRect(Nn.Bg, Offset(x, size.height - 10.dp.toPx() - hole.height), hole, CornerRadius(3.dp.toPx()))
        x += step
    }
}

/** Gambar adegan bila sumbernya punya; kalau tidak, posternya utuh di atas versi buramnya. */
@Composable
fun ScreenCard(a: Anime, width: Float, accent: Color, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(m.radius.dp)
    Box(Modifier.fillMaxWidth().press(src, shape, onClick = onClick).aspectRatio(16f / 9f).tilt(shape, 4f).background(Nn.S1)) {
        val poster = a.backdrop.isEmpty()
        if (!poster) Cover(a.backdrop, null, width, Modifier.fillMaxSize())
        else {
            SoftBackdrop(coverOf(a), Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Nn.Bg.copy(alpha = .45f)))
            Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(10.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape((m.radius * .7f).dp))) { Cover(coverOf(a), null, width * .34f, Modifier.fillMaxSize()) }
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.4f to Color.Transparent, 1f to Color(0xE60B1018))))
        PlayMark(src.hovered(), accent = accent)
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth(if (poster) .64f else 1f).padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(a.title, fontSize = (m.small + 1.5f).sp, lineHeight = (m.small * 1.4f).sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(filmMeta(a), fontSize = m.small.sp, color = Nn.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

internal fun filmMeta(a: Anime) = listOfNotNull(
    if (a.type.equals("Movie", true)) "Film" else a.type.ifBlank { null }, a.year?.takeIf { it > 0 }?.toString(), fmtScore(a.score).takeIf { it.isNotEmpty() }?.let { "Skor $it" },
).joinToString("   ")
