package com.ninonime.app.ui.komik

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.komik.KomikFacts
import com.ninonime.app.data.komik.KomikFilters
import com.ninonime.app.data.komik.KomikImg
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikPoster
import com.ninonime.app.ui.common.edgeToEdge
import com.ninonime.app.ui.cover.COVER_RATIO
import com.ninonime.app.ui.cover.ComicImage
import com.ninonime.app.ui.cover.CoverBadge
import com.ninonime.app.ui.cover.CoverTitle
import com.ninonime.app.ui.cover.SoftCover
import com.ninonime.app.ui.cover.phoneLayout
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/* Rak Manga dipakai di semua layar: di tablet kartu sorotannya di kiri dan bukunya digeser di kanannya. Rak Manhwa dan Manhua di sini khusus HP tegak.
   Rak Beranda Ninokuu di HP tegak, sengaja berbeda dari rak NinoNime (ui/cover/PhoneLayouts.kt): Manga = rak buku, Manhwa = kartu tinggi webtoon,
   Manhua = tiket dua baris dengan nomor chapter besar. Tablet, HP miring, dan PC tetap memakai KomikShelf biasa. */

@Composable
internal fun PhoneKomikShelf(type: String, items: List<KomikItem>, row: LazyListState, onOpen: (KomikItem) -> Unit, onRead: (KomikItem) -> Unit) = when (type) {
    // hanya rak ini yang membuka seperti buku; komik yang sama bisa juga diketuk dari rak lain, jadi asal ketukannya ditandai di sini
    "manga" -> LocalBooks.current.let { books ->
        val open = { c: KomikItem -> books?.asBook = true; onOpen(c) }
        if (phoneLayout()) BookShelf(items, open, onRead) else WideBookShelf(items, row, open, onRead)
    }
    "manhua" -> TicketShelf(items, row, onOpen)
    else -> TallShelf(items, row, onOpen)
}

@Composable
internal fun PhoneKomikSkeleton(type: String) = when (type) { "manga" -> if (phoneLayout()) BookSkeleton() else WideBookSkeleton(); "manhua" -> TicketSkeleton(); else -> TallSkeleton() }

/** Lebar isi Beranda (tepi 20 dp kiri dan kanan). */
@Composable
private fun contentWidth(): Dp = (LocalConfiguration.current.screenWidthDp - 40).dp

/** Keterangan kartu; yang tidak diketahui kosong dan tidak ditampilkan. */
private class Info(val chapter: String, val genres: List<String>, val score: String)

@Composable
private fun infoOf(c: KomikItem): Info {
    val missing = KomikFacts.missing(c)
    if (missing) LaunchedEffect(c.src, c.id) { KomikFacts.find(c) }
    val facts = if (missing) KomikFacts.of(c) else null
    return remember(c, facts) {
        Info(c.chapter.ifEmpty { facts?.chapter.orEmpty() }, KomikFilters.shown(c.genres.ifEmpty { facts?.genres.orEmpty() }), scoreText(c.score.ifEmpty { c.rating }, c.src))
    }
}

@Composable
private fun Art(c: KomikItem, modifier: Modifier) = ComicImage(c.src, c.id, c.cover, c.title, modifier, w = 420)

@Composable
private fun SoftComic(c: KomikItem, modifier: Modifier) {
    val url = remember(c.cover) { KomikImg.direct(c.cover) }
    val headers = remember(c.src, c.cover) { KomikPoster.referer(c.src, c.cover)?.let { mapOf("Referer" to it) }.orEmpty() }
    SoftCover(url, modifier, headers)
}

@Composable
private fun Small(text: String, modifier: Modifier = Modifier, color: Color = Nn.Mu, lines: Int = 1) {
    if (text.isNotEmpty()) Text(text, modifier, fontSize = 11.5.sp, lineHeight = 15.5.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

// ---------------------------------------------------------------- Manga: satu buku sorotan, lalu rak dua kolom
private val BookShape = RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp, topEnd = 9.dp, bottomEnd = 9.dp)          // punggung buku di kiri
private val PanelShape = RoundedCornerShape(16.dp)
private val SPINE = Brush.horizontalGradient(0f to Color(0x66000000), .05f to Color(0x1AFFFFFF), .09f to Color(0x33000000), .14f to Color.Transparent)
private val COL_GAP = 14.dp

/** Sampul utuh bergaya buku: lipatan punggung di tepi kiri. */
@Composable
private fun Book(c: KomikItem, modifier: Modifier) = Box(
    modifier.aspectRatio(COVER_RATIO).bookCover(c.src, c.id, 6.dp) { m -> ComicImage(c.src, c.id, c.cover, c.title, m, w = 420, crop = true) }.clip(BookShape).background(Nn.S2),
) {
    Art(c, Modifier.fillMaxSize())
    Box(Modifier.fillMaxSize().background(SPINE))
}

@Composable
private fun featureHeight(): Dp = contentWidth() * .66f
@Composable
private fun panelHeight(): Dp = (contentWidth() - COL_GAP) / 2 * 1.06f

@Composable
private fun BookShelf(items: List<KomikItem>, onOpen: (KomikItem) -> Unit, onRead: (KomikItem) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
    Feature(items.first(), Modifier.fillMaxWidth().height(featureHeight()), { onOpen(items.first()) }) { onRead(items.first()) }
    items.drop(1).take(4).chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(COL_GAP)) {
            pair.forEach { c -> ShelfBook(c, panelHeight(), Modifier.weight(1f)) { onOpen(c) } }
            if (pair.size == 1) Box(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Feature(c: KomikItem, modifier: Modifier, onOpen: () -> Unit, onRead: () -> Unit) {
    val info = infoOf(c)
    Row(
        modifier.clip(RoundedCornerShape(20.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(20.dp)).clickable(onClick = onOpen).padding(12.dp),
        Arrangement.spacedBy(15.dp),
    ) {
        Book(c, Modifier.fillMaxHeight())
        Column(Modifier.weight(1f).fillMaxHeight().padding(top = 2.dp)) {
            // tulisan mengalah bila huruf HP diperbesar; tombolnya selalu utuh
            Column(Modifier.weight(1f).clipToBounds(), Arrangement.spacedBy(6.dp)) {
                Text("BARU DIPERBARUI", fontSize = 9.5.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(c.title, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (info.chapter.isNotEmpty()) Text("Chapter ${info.chapter}", fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Small(info.genres.take(3).joinToString(", "), lines = 2)
            }
            Row(
                Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Nn.Red).clickable(onClick = onRead).padding(vertical = 11.dp),
                Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
            ) {
                Icon(KomikIcons.get("read", 2.2f), null, Modifier.size(18.dp), Color.White)
                Text("Baca", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
            }
        }
    }
}

/** Buku berdiri di papan rak: sampul utuh di atas versi buramnya. */
@Composable
private fun ShelfBook(c: KomikItem, height: Dp, modifier: Modifier, onOpen: () -> Unit) {
    val info = infoOf(c)
    Column(modifier.clip(PanelShape).clickable(onClick = onOpen), Arrangement.spacedBy(9.dp)) {
        Box(Modifier.fillMaxWidth().height(height).clip(PanelShape).background(Nn.S1), Alignment.BottomCenter) {
            SoftComic(c, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Color(0xB30B1018)))
            Book(c, Modifier.padding(top = 13.dp, bottom = 7.dp).fillMaxHeight())
            Box(Modifier.fillMaxWidth().height(7.dp).background(Nn.Line))
        }
        Column(Modifier.padding(start = 2.dp, end = 2.dp, bottom = 4.dp), Arrangement.spacedBy(3.dp)) {
            // di atas judul, supaya judul satu baris tidak menyisakan celah di tengah
            Small(listOf(if (info.chapter.isEmpty()) "" else "Ch. ${info.chapter}", info.genres.firstOrNull().orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { " " }, Modifier.padding(horizontal = 2.dp), Nn.Gold)
            CoverTitle(c.title)
        }
    }
}

@Composable
private fun BookSkeleton() = Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
    Box(Modifier.fillMaxWidth().height(featureHeight()).clip(RoundedCornerShape(20.dp)).background(Nn.S1))
    repeat(2) {
        Row(horizontalArrangement = Arrangement.spacedBy(COL_GAP)) {
            repeat(2) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(9.dp)) {
                    Box(Modifier.fillMaxWidth().height(panelHeight()).clip(PanelShape).background(Nn.S1))
                    Column(Modifier.padding(bottom = 4.dp), Arrangement.spacedBy(3.dp)) { CoverTitle(" "); Small(" ") }
                }
            }
        }
    }
}

/** Ukuran rak lebar, dari lebar isinya: tinggi buku dan tulisannya sejajar dengan kartu sorotan. */
private class WideBooks(w: Dp) {
    val feature = (w * .42f).coerceIn(290.dp, 380.dp)
    val height = feature * .66f
    val panel = height - 64.dp
    val book = panel * .82f
}

/** Layar lebar: kartu sorotan diam di kiri, buku lainnya berjajar di rak yang bisa digeser sampai tepi layar. */
@Composable
private fun WideBookShelf(items: List<KomikItem>, row: LazyListState, onOpen: (KomikItem) -> Unit, onRead: (KomikItem) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val s = WideBooks(maxWidth)
    Row(Modifier.edgeToEdge(20.dp).padding(start = 20.dp)) {
        Feature(items.first(), Modifier.width(s.feature).height(s.height), { onOpen(items.first()) }) { onRead(items.first()) }
        LazyRow(Modifier.weight(1f), row, PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(COL_GAP)) {
            itemsIndexed(items.drop(1), key = { i, c -> "${c.src}|${c.id}_$i" }) { _, c -> ShelfBook(c, s.panel, Modifier.width(s.book)) { onOpen(c) } }
        }
    }
}

@Composable
private fun WideBookSkeleton() = BoxWithConstraints(Modifier.fillMaxWidth().clipToBounds()) {
    val s = WideBooks(maxWidth)
    val rest = ((maxWidth - s.feature) / (s.book + 20.dp)).toInt().coerceAtLeast(1)
    Row(Modifier.height(s.height), Arrangement.spacedBy(20.dp)) {
        Box(Modifier.width(s.feature).fillMaxHeight().clip(RoundedCornerShape(20.dp)).background(Nn.S1))
        repeat(rest) { Box(Modifier.width(s.book).height(s.panel).clip(PanelShape).background(Nn.S1)) }
    }
}

// ---------------------------------------------------------------- Manhwa: kartu tinggi khas webtoon, kartu ketiga mengintip di tepi
private val TallShape = RoundedCornerShape(18.dp)
private val TALL_GAP = 12.dp
private val MELT = Brush.verticalGradient(.6f to Color.Transparent, 1f to Nn.S1)          // sampul melebur ke bagian tulisannya
@Composable
private fun tallWidth(): Dp = ((contentWidth() - TALL_GAP) / 2 - 5.dp).coerceAtMost(200.dp)

@Composable
private fun TallShelf(items: List<KomikItem>, row: LazyListState, onOpen: (KomikItem) -> Unit) {
    val w = tallWidth()
    LazyRow(Modifier.edgeToEdge(20.dp), row, PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(TALL_GAP)) {
        itemsIndexed(items, key = { i, c -> "${c.src}|${c.id}_$i" }) { _, c -> TallCard(c, Modifier.width(w)) { onOpen(c) } }
    }
}

@Composable
private fun TallCard(c: KomikItem, modifier: Modifier, onOpen: () -> Unit) {
    val info = infoOf(c)
    Column(modifier.clip(TallShape).background(Nn.S1).clickable(onClick = onOpen)) {
        Box(Modifier.fillMaxWidth().aspectRatio(COVER_RATIO)) {
            Art(c, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(MELT))
            if (info.score.isNotEmpty()) CoverBadge("★ ${info.score}", Modifier.align(Alignment.TopEnd).padding(9.dp))
            if (info.chapter.isNotEmpty()) CoverBadge("Chapter ${info.chapter}", Modifier.align(Alignment.BottomStart).padding(start = 11.dp, bottom = 3.dp), Color.White, Nn.Red, 11f)
        }
        Column(Modifier.padding(start = 9.dp, end = 9.dp, top = 8.dp, bottom = 12.dp), Arrangement.spacedBy(3.dp)) {
            Small(info.genres.take(2).joinToString(" · ").ifEmpty { " " }, Modifier.padding(horizontal = 2.dp))
            CoverTitle(c.title)
        }
    }
}

@Composable
private fun TallSkeleton() = Row(Modifier.fillMaxWidth().clipToBounds(), Arrangement.spacedBy(TALL_GAP)) {
    repeat(2) {
        Column(Modifier.width(tallWidth()).clip(TallShape).background(Nn.S1)) {
            Box(Modifier.fillMaxWidth().aspectRatio(COVER_RATIO))
            Column(Modifier.padding(start = 9.dp, end = 9.dp, top = 8.dp, bottom = 12.dp), Arrangement.spacedBy(3.dp)) { CoverTitle(" "); Small(" ") }
        }
    }
}

// ---------------------------------------------------------------- Manhua: tiket ringkas dua baris, nomor chapter jadi pusat perhatian
private val TicketShape = RoundedCornerShape(14.dp)
private val TICKET_H = 84.dp
private val STUB_W = 68.dp
@Composable
private fun ticketWidth(): Dp = (contentWidth() * .9f).coerceAtMost(360.dp)

@Composable
private fun TicketShelf(items: List<KomikItem>, row: LazyListState, onOpen: (KomikItem) -> Unit) {
    val w = ticketWidth()
    LazyRow(Modifier.edgeToEdge(20.dp), row, PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        itemsIndexed(items.chunked(2), key = { i, p -> "${p.first().src}|${p.first().id}_$i" }) { _, p ->
            Column(Modifier.width(w), Arrangement.spacedBy(10.dp)) { p.forEach { c -> Ticket(c) { onOpen(c) } } }
        }
    }
}

@Composable
private fun Ticket(c: KomikItem, onOpen: () -> Unit) {
    val info = infoOf(c)
    Row(Modifier.fillMaxWidth().height(TICKET_H).clip(TicketShape).background(Nn.S1).clickable(onClick = onOpen), verticalAlignment = Alignment.CenterVertically) {
        Art(c, Modifier.fillMaxHeight().aspectRatio(COVER_RATIO).background(Nn.S2))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), Arrangement.spacedBy(4.dp)) {
            Text(c.title, fontSize = 13.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Small(info.genres.take(3).joinToString(" · "))
        }
        if (info.chapter.isNotEmpty()) {
            Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 14.dp).background(Nn.Line))
            Column(Modifier.width(STUB_W), Arrangement.spacedBy(1.dp), Alignment.CenterHorizontally) {
                Text("CHAPTER", fontSize = 8.5.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = .8.sp, color = Nn.Mu, maxLines = 1, softWrap = false)
                Text(info.chapter, fontSize = when { info.chapter.length <= 3 -> 24.sp; info.chapter.length == 4 -> 20.sp; else -> 15.sp }, lineHeight = 28.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Gold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun TicketSkeleton() = Column(Modifier.width(ticketWidth()), Arrangement.spacedBy(10.dp)) { repeat(2) { Box(Modifier.fillMaxWidth().height(TICKET_H).clip(TicketShape).background(Nn.S1)) } }
