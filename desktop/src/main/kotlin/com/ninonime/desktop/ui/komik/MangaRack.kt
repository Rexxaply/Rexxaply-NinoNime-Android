package com.ninonime.desktop.ui.komik

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.komik.KomikFacts
import com.ninonime.app.data.komik.KomikFilters
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.ui.komik.bookCover
import com.ninonime.desktop.komik.ComicCovers
import com.ninonime.desktop.komik.ComicFetch
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.layout.RackLayout
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Arrow
import com.ninonime.desktop.ui.common.MainButton
import com.ninonime.desktop.ui.common.MovingCover
import com.ninonime.desktop.ui.common.RowGlide
import com.ninonime.desktop.ui.common.SoftBackdrop
import com.ninonime.desktop.ui.common.grabX
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

private val BookShape = RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp, topEnd = 9.dp, bottomEnd = 9.dp)          // punggung buku di kiri
private val SPINE = Brush.horizontalGradient(0f to Color(0x66000000), .05f to Color(0x1AFFFFFF), .09f to Color(0x33000000), .14f to Color.Transparent)

/** Rak Manga, sama dengan di HP: satu kartu sorotan, lalu buku yang berdiri di papannya. Di jendela lebar bukunya digeser di kanan kartu sorotan. */
@Composable
internal fun MangaRack(items: List<KomikItem>, onOpen: (KomikItem) -> Unit, onRead: (KomikItem) -> Unit) {
    val m = LocalMetrics.current
    val l = remember(m) { RackLayout(m) }
    val first = items.first()
    if (l.beside) Row(Modifier.fillMaxWidth().padding(start = m.pad.dp)) {
        Feature(first, l, { onOpen(first) }) { onRead(first) }
        Books(items.drop(1), l, m.gap, Modifier.weight(1f), onOpen)
    } else Column(verticalArrangement = Arrangement.spacedBy(m.gap.dp)) {
        Box(Modifier.padding(horizontal = m.pad.dp)) { Feature(first, l, { onOpen(first) }) { onRead(first) } }
        Books(items.drop(1), l, m.pad, Modifier.fillMaxWidth(), onOpen)
    }
}

@Composable
private fun Books(items: List<KomikItem>, l: RackLayout, start: Float, modifier: Modifier, onOpen: (KomikItem) -> Unit) {
    val m = LocalMetrics.current
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val step = with(LocalDensity.current) { (l.slot + m.gap).dp.toPx() }
    val glide = remember(list, scope, step) { RowGlide(list, scope) { step } }
    val src = remember { MutableInteractionSource() }
    val near = src.hovered()
    Box(modifier.hoverable(src)) {
        LazyRow(
            Modifier.fillMaxWidth().grabX(glide, glide::hold, glide::move, glide::release), list,
            contentPadding = PaddingValues(start = start.dp, end = m.pad.dp), horizontalArrangement = Arrangement.spacedBy(m.gap.dp),
        ) { items(items.size, key = { items[it].src + items[it].id }) { i -> ShelfBook(items[i], l) { onOpen(items[i]) } } }
        if (!m.compact) {
            Arrow(near && list.canScrollBackward, "back", "Geser Manga ke kiri", Alignment.CenterStart) { glide.jump(-3) }
            Arrow(near && list.canScrollForward, "chev", "Geser Manga ke kanan", Alignment.CenterEnd) { glide.jump(3) }
        }
    }
}

/** Nomor chapter terbaru dan genrenya; sumber yang daftarnya tidak memuat keduanya dilengkapi di belakang layar. */
@Composable
private fun factsOf(c: KomikItem): Pair<String, List<String>> {
    val missing = KomikFacts.missing(c)
    if (missing) LaunchedEffect(c.src, c.id) { KomikFacts.find(c) }
    val f = if (missing) KomikFacts.of(c) else null
    return remember(c, f) { c.chapter.ifEmpty { f?.chapter.orEmpty() } to KomikFilters.shown(c.genres.ifEmpty { f?.genres.orEmpty() }) }
}

/** Sampul bergaya buku, lipatan punggungnya di kiri. Sampul inilah yang membuka saat kartunya diklik. */
@Composable
private fun Book(c: KomikItem, width: Float, modifier: Modifier) = Box(
    modifier.aspectRatio(2f / 3f).bookCover(c.src, c.id, 6.dp) { mod -> MovingCover(ComicFetch.cover(c.src, ComicCovers.of(c.src, c.id) ?: c.cover), width, false, mod) }.clip(BookShape).background(Nn.S2),
) {
    ComicCover(c.src, c.id, c.cover, null, width, Modifier.fillMaxSize())
    Box(Modifier.fillMaxSize().background(SPINE))
}

@Composable
private fun Feature(c: KomikItem, l: RackLayout, onOpen: () -> Unit, onRead: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape((m.radius * 1.4f).dp)
    val (chapter, genres) = factsOf(c)
    val pad = l.height * .06f
    val cover = (l.height - 2 * pad) * 2 / 3
    Row(
        Modifier.width(l.feature.dp).height(l.height.dp).press(src, shape, onClick = onOpen).background(if (src.hovered()) Nn.S2 else Nn.S1).border(1.dp, Nn.Line, shape).padding(pad.dp),
        Arrangement.spacedBy((pad * 1.2f).dp),
    ) {
        Book(c, cover, Modifier.fillMaxHeight())
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(7.dp)) {
                Text("BARU DIPERBARUI", fontSize = (m.small - 2f).sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(c.title, fontSize = m.h2.sp, lineHeight = (m.h2 * 1.25f).sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (chapter.isNotEmpty()) Text("Chapter $chapter", fontSize = m.text.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, maxLines = 1)
                if (genres.isNotEmpty()) Text(genres.take(3).joinToString(", "), Modifier.weight(1f, fill = false), fontSize = m.small.sp, lineHeight = (m.small * 1.4f).sp, color = Nn.Mu, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            MainButton("Baca", Modifier.fillMaxWidth(), icon = "read", onClick = onRead)
        }
    }
}

/** Buku berdiri di papan rak di atas versi buram sampulnya, dan terangkat sedikit saat disorot. */
@Composable
private fun ShelfBook(c: KomikItem, l: RackLayout, onOpen: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val over = src.hovered()
    val lift by animateFloatAsState(if (over) 1f else 0f, spring(dampingRatio = .6f, stiffness = 320f))
    val shape = RoundedCornerShape((m.radius * 1.2f).dp)
    val (chapter, genres) = factsOf(c)
    Column(Modifier.width(l.slot.dp).press(src, RoundedCornerShape((m.radius * 1.2f).dp, (m.radius * 1.2f).dp, 4.dp, 4.dp), onClick = onOpen), Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().height(l.panel.dp).clip(shape).background(Nn.S1), Alignment.BottomCenter) {
            SoftBackdrop(ComicFetch.cover(c.src, ComicCovers.of(c.src, c.id) ?: c.cover), Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Color(0xB30B1018)))
            Book(c, l.cover, Modifier.padding(top = RackLayout.EDGE.dp, bottom = 7.dp).fillMaxHeight().graphicsLayer { translationY = -5.dp.toPx() * lift })
            Box(Modifier.fillMaxWidth().height(7.dp).background(Nn.Line))
        }
        Column(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(3.dp)) {
            Text(listOf(if (chapter.isEmpty()) "" else "Ch. $chapter", genres.firstOrNull().orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { " " }, fontSize = (m.small - 1f).sp, fontWeight = FontWeight.Bold, color = Nn.Gold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(c.title, fontSize = m.small.sp, lineHeight = (m.small * 1.35f).sp, fontWeight = FontWeight.Bold, color = if (over) Nn.RedT else Nn.Tx, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
