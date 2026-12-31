package com.ninonime.desktop.ui.komik

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.GenreArt
import com.ninonime.app.data.komik.KomikFacts
import com.ninonime.app.data.komik.KomikFilters
import com.ninonime.app.data.komik.KomikHistItem
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.komik.KomikPicks
import com.ninonime.desktop.komik.ComicList
import com.ninonime.desktop.komik.ComicTab
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.layout.Fit
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.theme.clear
import com.ninonime.desktop.ui.common.Chip
import com.ninonime.desktop.ui.common.DragRow
import com.ninonime.desktop.ui.common.RowSkeleton
import com.ninonime.desktop.ui.common.SectionTitle
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.common.tilt
import com.ninonime.desktop.ui.common.titled

/* Rak Beranda Ninokuu, susunannya sama dengan di HP (`:app` ui/komik/HomeShelves.kt): sampul bersih tanpa pita dan lencana, judul dan keterangannya di bawah atau di sampingnya. */

private const val STACK = 3          // baris per lembar New Update
private const val ROW = 96

/** Membuka Jelajah dengan saringan ini. */
internal fun find(type: String = "", status: String = "", sort: String = "update", genre: String? = null) {
    val id = genre?.let { g -> GenreArt.find(Comics.filters[Comics.query.src]?.genres.orEmpty(), g) { it.name }?.id }
    Comics.query = Comics.query.copy(q = "", type = type, status = status, sort = sort, genres = listOfNotNull(id)); Comics.tab = ComicTab.FIND
}

/** Nomor chapter dan genre kartunya; yang tidak dimuat daftar sumbernya dilengkapi di belakang layar. */
@Composable
private fun factsOf(c: KomikItem): Pair<String, List<String>> {
    val missing = KomikFacts.missing(c)
    if (missing) LaunchedEffect(c.src, c.id) { KomikFacts.find(c) }
    val f = if (missing) KomikFacts.of(c) else null
    return remember(c, f) { c.chapter.ifEmpty { f?.chapter.orEmpty() } to KomikFilters.shown(c.genres.ifEmpty { f?.genres.orEmpty() }) }
}

/** New Update: daftar ringkas tiga baris per lembar yang bisa digeser. */
@Composable
internal fun FreshList(list: ComicList, onOpen: (KomikItem) -> Unit) {
    val m = LocalMetrics.current
    val items = list.items
    if (items == null) { if (list.error == null) RowSkeleton("New Update", m.reads, 1.1f); return }
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("New Update", "update", Color(0xFFFF8A4C)) { find() }
        DragRow("New Update", remember(items) { items.chunked(STACK) }, m.reads, { p -> p.first().let { it.src + it.id } }) { p, _ ->
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { p.forEach { c -> FreshRow(c) { onOpen(c) } } }
        }
    }
}

@Composable
private fun FreshRow(c: KomikItem, rank: Int = 0, onOpen: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (src.hovered()) Nn.S1 else Nn.S1.clear())
    val (chapter, genres) = factsOf(c)
    Row(Modifier.fillMaxWidth().height(ROW.dp).press(src, RoundedCornerShape(14.dp), onClick = onOpen).background(bg).padding(6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        if (rank > 0) Text("$rank", Modifier.width(34.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Nn.Soft, textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
        Box(Modifier.fillMaxHeight().aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).background(Nn.S2)) { ComicCover(c.src, c.id, c.cover, null, 70f, Modifier.fillMaxSize()) }
        Column(Modifier.weight(1f).padding(end = 6.dp), Arrangement.spacedBy(3.dp)) {
            Text(c.title, fontSize = (m.small + .5f).sp, lineHeight = (m.small * 1.35f).sp, fontWeight = FontWeight.Bold, color = if (src.hovered()) Nn.RedT else Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Line(if (chapter.isEmpty()) "" else "Chapter $chapter", Nn.Gold)
            Line((listOf(if (c.type.isEmpty()) "" else Comics.typeName(c.type)) + genres.take(2)).filter { it.isNotEmpty() }.joinToString(" · "), Nn.Mu)
        }
    }
}

@Composable
private fun Line(text: String, color: Color) { if (text.isNotEmpty()) Text(text, fontSize = (LocalMetrics.current.small - 1f).sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis) }

/** Koleksi: satu kisi sampul bersih, jenisnya dipilih lewat tombol di atasnya. */
@Composable
internal fun KindGrid(kinds: List<Triple<String, String, ComicList>>, onOpen: (KomikItem) -> Unit) {
    val m = LocalMetrics.current
    var picked by rememberSaveable { mutableStateOf("manga") }
    // jenis yang tidak dimiliki sumbernya tidak ditawarkan
    val shown = kinds.filter { it.third.items?.isNotEmpty() ?: (it.third.error == null) }
    val now = shown.firstOrNull { it.first == picked } ?: shown.firstOrNull() ?: return
    val cols = m.posters.count; val rows = if (cols <= 4) 3 else 2
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("Koleksi", "genre", Nn.RedT) { find(now.first) }
        Row(Modifier.padding(horizontal = m.pad.dp), Arrangement.spacedBy(8.dp)) { for ((id, name) in shown) Chip(name, id == now.first) { picked = id } }
        // hanya baris yang penuh; selama dimuat tempatnya sudah setinggi isinya supaya halaman tidak melompat
        val items = now.third.items?.take(cols * rows)?.let { l -> if (l.size > cols) l.take(l.size / cols * cols) else l }
        Column(Modifier.padding(horizontal = m.pad.dp).padding(top = 6.dp), Arrangement.spacedBy((m.gap * 1.3f).dp)) {
            for (r in 0 until if (items == null) rows else (items.size + cols - 1) / cols) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(m.gap.dp)) {
                repeat(cols) { i ->
                    val c = items?.getOrNull(r * cols + i)
                    Box(Modifier.weight(1f)) { if (c != null) key(c.src, c.id) { Tile(c) { onOpen(c) } } else if (items == null) Box(Modifier.fillMaxWidth().aspectRatio(.56f).background(Nn.S1, RoundedCornerShape(m.radius.dp))) }
                }
            }
        }
    }
}

@Composable
private fun Tile(c: KomikItem, width: Float = LocalMetrics.current.posters.width, star: String = "", onOpen: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val (chapter, genres) = factsOf(c)
    Column(Modifier.fillMaxWidth().press(src, titled(m.radius), onClick = onOpen)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).tilt(RoundedCornerShape(m.radius.dp)).background(Nn.S2)) { ComicCover(c.src, c.id, c.cover, null, width, Modifier.fillMaxSize()) }
        // tinggi judulnya selalu dua baris supaya keterangan sebaris rata
        Text(c.title, Modifier.padding(start = 2.dp, end = 2.dp, top = 9.dp, bottom = 2.dp), fontSize = m.small.sp, lineHeight = (m.small * 1.35f).sp, fontWeight = FontWeight.Bold, color = if (src.hovered()) Nn.RedT else Nn.Tx, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
        Box(Modifier.padding(start = 2.dp, end = 2.dp, bottom = 4.dp)) { Line(listOf(if (star.isNotEmpty()) "★ $star" else if (chapter.isEmpty()) "" else "Ch. $chapter", genres.firstOrNull().orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { " " }, Nn.Mu) }
    }
}

// ---------------------------------------------------------------- rak tambahan: hilang sendiri kalau sumbernya tidak punya isinya

/** Isi rak tambahan: [pool] = daftar populer yang panjang, [genre] = genre hari ini, [alike] = bacaan terakhir dan yang mirip dengannya. */
internal class HomeFeed(val src: String, val pool: ComicList, val done: ComicList, val genre: Pair<String, ComicList>?, val alike: Pair<KomikHistItem, ComicList>?)

/** null = masih dimuat. Gagal = kosong, jadi raknya tidak tampil; sumber yang bermasalah sudah diberitahukan di atasnya. */
internal fun ComicList.ready(): List<KomikItem>? = items ?: if (error != null) emptyList() else null

@Composable
private fun Note(text: String) = Text(text, Modifier.padding(horizontal = LocalMetrics.current.pad.dp), fontSize = 13.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** Satu baris sampul yang digeser ke samping. [list] null = masih dimuat. */
@Composable
internal fun CoverRow(title: String, icon: String, accent: Color, note: String, list: List<KomikItem>?, onAll: (() -> Unit)?, fit: Fit = LocalMetrics.current.posters, stars: Boolean = false, onOpen: (KomikItem) -> Unit) {
    if (list == null) { RowSkeleton(title, fit, .56f); return }
    if (list.size < 3) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SectionTitle(title, icon, accent, onAll)
        Note(note)
        DragRow(title, list, fit, { it.src + it.id }, Modifier.padding(top = 10.dp)) { c, _ -> Tile(c, fit.width, if (stars) KomikPicks.label(c) else "") { onOpen(c) } }
    }
}

/** Pilihan terbaik: sampulnya lebih besar, dengan skor bila sumbernya memberi skor. */
@Composable
internal fun BestRow(feed: HomeFeed, onOpen: (KomikItem) -> Unit) {
    val pool = feed.pool.ready(); val best = remember(pool) { pool?.let { KomikPicks.best(it) } }
    val rated = best != null && best.all { KomikPicks.score(it) > 0 }
    val m = LocalMetrics.current; val n = (m.posters.count - 2).coerceAtLeast(2)
    CoverRow("Pilihan terbaik", "star", Nn.Gold, if (rated) "Skor tinggi dan banyak dibaca" else "Beragam genre, semuanya banyak dibaca", best, null, Fit(n, (m.content - 2 * m.pad - m.gap * (n - 1)) / n), rated, onOpen)
}

/** Paling banyak dibaca: melanjutkan Top 10, bernomor mulai 11. */
@Composable
internal fun MostList(feed: HomeFeed, onOpen: (KomikItem) -> Unit) {
    val m = LocalMetrics.current
    val pool = feed.pool.ready() ?: return RowSkeleton("Paling banyak dibaca", m.reads, 1.1f)
    val most = remember(pool) { KomikPicks.most(pool).chunked(STACK) }
    if (most.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SectionTitle("Paling banyak dibaca", "hot", Color(0xFFFF8A4C)) { find(sort = "popular") }
        Note("Lanjutan Top 10 populer")
        DragRow("Paling banyak dibaca", most, m.reads, { it.first().rank }, Modifier.padding(top = 8.dp)) { p, _ ->
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { p.forEach { r -> FreshRow(r.item, r.rank) { onOpen(r.item) } } }
        }
    }
}

/** Mirip bacaan terakhir; yang sudah pernah dibaca tidak ditawarkan lagi. */
@Composable
internal fun SimilarRow(last: KomikHistItem, list: ComicList, onOpen: (KomikItem) -> Unit) {
    val read = remember(KomikLibrary.hist) { KomikLibrary.hist.mapTo(HashSet()) { "${it.src}|${it.id}" } }
    val items = list.ready()
    CoverRow("Mirip bacaanmu", "history", Nn.RedT, "Karena kamu baca ${last.title}", remember(items, read) { items?.filter { "${it.src}|${it.id}" !in read } }, null, onOpen = onOpen)
}
