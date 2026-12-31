package com.ninonime.app.ui.komik

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikFacts
import com.ninonime.app.data.komik.KomikFilters
import com.ninonime.app.data.komik.KomikHistItem
import com.ninonime.app.data.komik.KomikHomeFeed
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikPageList
import com.ninonime.app.data.komik.KomikPicks
import com.ninonime.app.ui.common.edgeToEdge
import com.ninonime.app.ui.cover.COVER_RATIO
import com.ninonime.app.ui.cover.ComicImage
import com.ninonime.app.ui.cover.CoverShape
import com.ninonime.app.ui.cover.CoverTitle
import com.ninonime.app.ui.theme.Nn

/* Rak Beranda Ninokuu. Satu bahasa untuk semuanya: sampul bersih tanpa pita dan lencana, lalu judul dan keterangannya di bawah atau di sampingnya. */

/** Pilihan di seksi Koleksi, urutannya sama dengan di PC. */
internal val HOME_KINDS = listOf("manga" to "Manga", "manhwa" to "Manhwa", "manhua" to "Manhua")
private const val STACK = 3          // baris per lembar New Update
private val ROW_H = 84.dp
private val GAP = 12.dp

/** Daftar yang isinya baru diminta saat raknya tampil, dan dimuat ulang kalau sudah basi. */
@Composable
private fun shelfOf(src: String, key: String, sort: String, ask: suspend (Int) -> KomikPageList = { p -> KomikApi.browse(src, type = key, sort = sort, page = p, limit = 15) }): Pair<KomikListState, () -> Unit> {
    val st = KomikCache.homeList(src, key, sort)
    val load = { st.more(KomikCache.scope, ask) }
    LaunchedEffect(st) {
        if (KomikCache.stale(st) || (st.error != null && st.items.isEmpty())) st.reset()
        if (!st.warm) load()
    }
    return st to load
}

/** Judul seksi, keterangan singkatnya, dan tombol "Lihat semua". [tools] = tombol tambahan di ujung kanan. */
@Composable
private fun Head(title: String, onAll: (() -> Unit)?, note: String = "", tools: @Composable () -> Unit = {}) = Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        SectionTitle(title)
        if (note.isNotEmpty()) Text(note, color = Nn.Mu, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (onAll != null) Text("Lihat semua", Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onAll).padding(horizontal = 6.dp, vertical = 6.dp), color = Nn.RedT, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
    tools()
}

/** Nomor chapter dan genre kartunya; yang tidak dimuat daftar sumbernya dilengkapi di belakang layar. */
@Composable
private fun factsOf(c: KomikItem): Pair<String, List<String>> {
    val missing = KomikFacts.missing(c)
    if (missing) LaunchedEffect(c.src, c.id) { KomikFacts.find(c) }
    val f = if (missing) KomikFacts.of(c) else null
    return remember(c, f) { c.chapter.ifEmpty { f?.chapter.orEmpty() } to KomikFilters.shown(c.genres.ifEmpty { f?.genres.orEmpty() }) }
}

@Composable
private fun Line(text: String, color: Color, bold: Boolean = false) {
    if (text.isNotEmpty()) Text(text, color = color, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** New Update: daftar ringkas tiga baris per lembar yang bisa digeser; di layar lebar beberapa lembar tampil sekaligus. */
@Composable
internal fun FreshShelf(title: String, src: String, sort: String, onAll: () -> Unit, onOpen: (KomikItem) -> Unit, tools: @Composable () -> Unit) {
    val (st, load) = shelfOf(src, "", sort)
    val row = KomikCache.homeRow(src, "", sort)
    val nearEnd by remember(row) { derivedStateOf { val l = row.layoutInfo; l.totalItemsCount > 0 && (l.visibleItemsInfo.lastOrNull()?.index ?: 0) >= l.totalItemsCount - 2 } }
    LaunchedEffect(nearEnd, st.items.size) { if (nearEnd && st.items.isNotEmpty() && st.error == null) load() }
    if (st.loadedAt > 0L && st.items.isEmpty() && !st.loading) return
    // lembar berikutnya mengintip di tepi, supaya terlihat bisa digeser
    val w = ((LocalConfiguration.current.screenWidthDp - 40) * .88f).coerceAtMost(330f).dp
    Column(Modifier.padding(top = 28.dp)) {
        Head(title, onAll, tools = tools)
        val err = st.error
        if (st.items.isEmpty() && err != null) KomikMessage(err, retry = load)
        else LazyRow(Modifier.edgeToEdge(20.dp), row, PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (st.items.isEmpty()) items(4, key = { "sk$it" }) { Column(Modifier.width(w), Arrangement.spacedBy(GAP)) { repeat(STACK) { FreshSkeleton() } } }
            itemsIndexed(st.items.chunked(STACK), key = { i, p -> "${p.first().src}|${p.first().id}_$i" }) { _, p ->
                Column(Modifier.width(w), Arrangement.spacedBy(GAP)) { p.forEach { c -> FreshRow(c) { onOpen(c) } } }
            }
            if (st.items.isNotEmpty() && err != null) item("err") { KomikMessage(err, retry = load, modifier = Modifier.width(220.dp)) }
        }
    }
}

@Composable
private fun FreshRow(c: KomikItem, rank: Int = 0, onOpen: () -> Unit) {
    val (chapter, genres) = factsOf(c)
    Row(Modifier.fillMaxWidth().height(ROW_H).clip(RoundedCornerShape(12.dp)).clickable(onClick = onOpen), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
        if (rank > 0) Text("$rank", Modifier.width(28.dp), color = Nn.Soft, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
        ComicImage(c.src, c.id, c.cover, c.title, Modifier.fillMaxHeight().aspectRatio(COVER_RATIO).clip(RoundedCornerShape(10.dp)).background(Nn.S2), w = 240)
        Column(Modifier.weight(1f).padding(end = 6.dp), Arrangement.spacedBy(3.dp)) {
            Text(c.title, color = Nn.Tx, fontSize = 14.sp, lineHeight = 18.5.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Line(if (chapter.isEmpty()) "" else "Chapter $chapter", Nn.Gold, true)
            Line((listOf(typeName(c.type)) + genres.take(2)).filter { it.isNotEmpty() }.joinToString(" · "), Nn.Mu)
        }
    }
}

@Composable
private fun FreshSkeleton() = Row(Modifier.fillMaxWidth().height(ROW_H), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
    val b = shimmerBrush()
    Box(Modifier.fillMaxHeight().aspectRatio(COVER_RATIO).clip(RoundedCornerShape(10.dp)).background(b))
    Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { for (part in listOf(.9f, .45f, .6f)) Box(Modifier.fillMaxWidth(part).height(12.dp).clip(RoundedCornerShape(4.dp)).background(b)) }
}

/** Koleksi: satu kisi sampul bersih, jenisnya dipilih lewat tombol di atasnya. HP tiga baris, layar lebar dua baris. */
@Composable
internal fun KindShelf(src: String, onAll: (String) -> Unit, onOpen: (KomikItem) -> Unit) {
    // jenis yang tidak dimiliki sumbernya tidak ditawarkan
    val kinds = HOME_KINDS.filter { (id, _) -> KomikCache.homeList(src, id, "update").let { it.loadedAt == 0L || it.items.isNotEmpty() || it.loading } }
    val kind = kinds.firstOrNull { it.first == KomikHomeState.kind }?.first ?: kinds.firstOrNull()?.first ?: return
    val (st, load) = shelfOf(src, kind, "update")
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 28.dp)) {
        val cols = if (maxWidth < 560.dp) 3 else ((maxWidth + GAP) / (128.dp + GAP)).toInt().coerceIn(4, 8)
        val rows = if (cols == 3) 3 else 2
        Column {
            Head("Koleksi", { onAll(kind) })
            Row(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(8.dp)) { for ((id, name) in kinds) TypeChip(name, id == kind) { KomikHomeState.kind = id } }
            val err = st.error
            if (st.items.isEmpty() && err != null) KomikMessage(err, retry = load)
            else {
                // hanya baris yang penuh; kosong = tempatnya disiapkan setinggi isinya supaya halaman tidak melompat
                val shown = st.items.take(cols * rows).let { l -> if (l.size > cols) l.take(l.size / cols * cols) else l }
                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    if (shown.isEmpty()) repeat(rows) { Row(horizontalArrangement = Arrangement.spacedBy(GAP)) { repeat(cols) { Box(Modifier.weight(1f)) { TileSkeleton() } } } }
                    else shown.chunked(cols).forEach { l ->
                        Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                            l.forEach { c -> Tile(c, Modifier.weight(1f)) { onOpen(c) } }
                            repeat(cols - l.size) { Box(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Tile(c: KomikItem, modifier: Modifier, star: String = "", onOpen: () -> Unit) {
    val (chapter, genres) = factsOf(c)
    Column(modifier.clip(CoverShape).clickable(onClick = onOpen)) {
        ComicImage(c.src, c.id, c.cover, c.title, Modifier.fillMaxWidth().aspectRatio(COVER_RATIO).clip(CoverShape).background(Nn.S2), w = 360)
        // tinggi judulnya selalu dua baris supaya keterangan sebaris rata
        CoverTitle(c.title, Modifier.padding(top = 8.dp))
        Box(Modifier.padding(start = 2.dp, end = 2.dp, top = 2.dp)) { Line(listOf(if (star.isNotEmpty()) "★ $star" else if (chapter.isEmpty()) "" else "Ch. $chapter", genres.firstOrNull().orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { " " }, Nn.Mu) }
    }
}

@Composable
private fun TileSkeleton() = Column {
    Box(Modifier.fillMaxWidth().aspectRatio(COVER_RATIO).clip(CoverShape).background(shimmerBrush()))
    CoverTitle(" ", Modifier.padding(top = 8.dp))
    Box(Modifier.padding(top = 2.dp)) { Line(" ", Nn.Mu) }
}

// ---------------------------------------------------------------- rak tambahan: hilang sendiri kalau sumbernya tidak punya isinya

/** Satu baris sampul yang digeser ke samping. [list] null = masih dimuat. */
@Composable
private fun CoverRow(title: String, note: String, list: List<KomikItem>?, onAll: (() -> Unit)?, big: Boolean = false, stars: Boolean = false, onOpen: (KomikItem) -> Unit) {
    if (list != null && list.size < 3) return
    val w = (if (big) 142 else 112).dp
    Column(Modifier.padding(top = 28.dp)) {
        Head(title, onAll, note)
        LazyRow(Modifier.edgeToEdge(20.dp), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(GAP)) {
            if (list == null) items(8, key = { "sk$it" }) { Box(Modifier.width(w)) { TileSkeleton() } }
            else itemsIndexed(list, key = { i, c -> "${c.src}|${c.id}_$i" }) { _, c -> Tile(c, Modifier.width(w), if (stars) KomikPicks.label(c) else "") { onOpen(c) } }
        }
    }
}

/** Isi rak, atau null selama masih dimuat. Gagal = kosong, jadi raknya tidak tampil; sumber yang sedang bermasalah sudah diberitahukan New Update. */
private fun KomikListState.ready(): List<KomikItem>? = if (items.isNotEmpty() || error != null || loadedAt > 0L) items else null

@Composable
private fun poolOf(src: String): List<KomikItem>? = shelfOf(src, "@populer", "popular") { KomikHomeFeed.pool(src) }.first.ready()

/** Pilihan terbaik: sampulnya lebih besar, dengan skor bila sumbernya memberi skor. */
@Composable
internal fun BestShelf(src: String, onOpen: (KomikItem) -> Unit) {
    val pool = poolOf(src); val best = remember(pool) { pool?.let { KomikPicks.best(it) } }
    val rated = best != null && best.all { KomikPicks.score(it) > 0 }
    CoverRow("Pilihan terbaik", if (rated) "Skor tinggi dan banyak dibaca" else "Beragam genre, semuanya banyak dibaca", best, null, big = true, stars = rated, onOpen = onOpen)
}

/** Paling banyak dibaca: melanjutkan Top 10, bernomor mulai 11. */
@Composable
internal fun MostShelf(src: String, onOpen: (KomikItem) -> Unit) {
    val pool = poolOf(src); val most = remember(pool) { pool?.let(KomikPicks::most) }
    if (most != null && most.isEmpty()) return
    val w = ((LocalConfiguration.current.screenWidthDp - 40) * .88f).coerceAtMost(330f).dp
    Column(Modifier.padding(top = 28.dp)) {
        Head("Paling banyak dibaca", null, "Lanjutan Top 10 populer")
        LazyRow(Modifier.edgeToEdge(20.dp), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (most == null) items(4, key = { "sk$it" }) { Column(Modifier.width(w), Arrangement.spacedBy(GAP)) { repeat(STACK) { FreshSkeleton() } } }
            else itemsIndexed(most.chunked(STACK), key = { _, p -> p.first().rank }) { _, p -> Column(Modifier.width(w), Arrangement.spacedBy(GAP)) { p.forEach { r -> FreshRow(r.item, r.rank) { onOpen(r.item) } } } }
        }
    }
}

/** Mirip bacaan terakhir. [read] = kunci "sumber|id" yang sudah pernah dibaca, tidak ditawarkan lagi. */
@Composable
internal fun SimilarShelf(last: KomikHistItem, read: Set<String>, onOpen: (KomikItem) -> Unit) {
    val items = shelfOf(last.src, "@mirip:${last.id}", "popular") { KomikHomeFeed.similar(last.src, last.id) }.first.ready()
    CoverRow("Mirip bacaanmu", "Karena kamu baca ${last.title}", remember(items, read) { items?.filter { "${it.src}|${it.id}" !in read } }, null, onOpen = onOpen)
}

@Composable
internal fun DoneShelf(src: String, onAll: () -> Unit, onOpen: (KomikItem) -> Unit) =
    CoverRow("Sudah tamat", "Bisa dibaca sampai habis", shelfOf(src, "@tamat", "popular") { p -> KomikHomeFeed.done(src, p) }.first.ready(), onAll, onOpen = onOpen)

/** Satu genre yang berganti tiap hari. */
@Composable
internal fun DailyShelf(src: String, onGenre: (String, String) -> Unit, onOpen: (KomikItem) -> Unit) {
    val have by produceState(emptyList<String>(), src) { value = emptyList(); runCatching { KomikHomeFeed.genres(src) }.onSuccess { value = it } }
    val name = remember(have) { KomikPicks.daily(have, KomikPicks.today(System.currentTimeMillis())) } ?: return
    CoverRow("Genre hari ini: $name", "Berganti setiap hari", shelfOf(src, "@genre:$name", "popular") { p -> KomikHomeFeed.genre(src, name, p) }.first.ready(), { onGenre(src, name) }, onOpen = onOpen)
}
