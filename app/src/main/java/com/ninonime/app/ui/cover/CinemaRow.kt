package com.ninonime.app.ui.cover

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.coverKey
import com.ninonime.app.ui.common.sharedCover
import com.ninonime.app.ui.theme.Nn

private val Purple = Color(0xFFA78BFA)
private val GAP = 12.dp

@Composable
internal fun screenWidth(): Dp = if (LocalConfiguration.current.screenWidthDp >= 600) 300.dp else 250.dp

/** Drama & Film: layar lebar 16:9 di atas pita film; lubang pitanya ikut berjalan saat barisnya digeser. */
@Composable
internal fun CinemaRow(items: List<Anime>, list: LazyListState, modifier: Modifier = Modifier, from: String = "drama") {
    val w = screenWidth()
    Box(modifier.fillMaxWidth().filmStrip(list, w + GAP)) {
        LazyRow(state = list, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 28.dp), horizontalArrangement = Arrangement.spacedBy(GAP)) {
            items(items, key = { it.id }) { a -> ScreenCard(a, Modifier.width(w), from) }
        }
    }
}

private fun Modifier.filmStrip(list: LazyListState, card: Dp) = drawBehind {
    drawRect(Brush.horizontalGradient(listOf(Color(0xFF161226), Color(0xFF1D1733), Color(0xFF161226))))
    val line = Size(size.width, 1.dp.toPx())
    drawRect(Purple.copy(alpha = .22f), size = line); drawRect(Purple.copy(alpha = .22f), Offset(0f, size.height - line.height), line)
    val hole = Size(15.dp.toPx(), 8.dp.toPx()); val step = 28.dp.toPx(); val round = CornerRadius(2.5.dp.toPx())
    var x = -((list.firstVisibleItemIndex * card.toPx() + list.firstVisibleItemScrollOffset) % step)
    while (x < size.width) {
        drawRoundRect(Nn.Bg, Offset(x, 10.dp.toPx()), hole, round)
        drawRoundRect(Nn.Bg, Offset(x, size.height - 10.dp.toPx() - hole.height), hole, round)
        x += step
    }
}

/** Gambar adegan bila sumbernya punya; kalau tidak, posternya utuh di atas versi buramnya. */
@Composable
private fun ScreenCard(a: Anime, modifier: Modifier, from: String) {
    val open = LocalOpenAnime.current
    val cover = uprightCover(a)
    val poster = a.backdrop.isEmpty()
    Box(modifier.aspectRatio(16f / 9f).clip(CoverShape).background(Nn.S1).clickable { open(a, from) }) {
        if (!poster) WholeImage(a.backdrop, Modifier.fillMaxSize(), ratio = 16f / 9f)
        else {
            SoftCover(cover, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Nn.Bg.copy(alpha = .45f)))
            Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(9.dp).sharedCover(coverKey(a.id, from)).aspectRatio(COVER_RATIO).clip(RoundedCornerShape(9.dp)).background(Nn.S2)) { PosterImage(cover, a.title, Modifier.fillMaxSize()) }
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.4f to Color.Transparent, 1f to Color(0xE60B1018))))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth(if (poster) .62f else 1f).padding(12.dp), Arrangement.spacedBy(2.dp)) {
            Text(a.title, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(filmMeta(a), fontSize = 11.5.sp, color = Nn.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
