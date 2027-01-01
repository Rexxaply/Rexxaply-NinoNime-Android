package com.ninonime.app.ui.komik

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import com.ninonime.app.data.komik.KomikReadMarks
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikChapter
import com.ninonime.app.data.komik.KomikDetail
import com.ninonime.app.data.komik.KomikDownloads
import com.ninonime.app.data.komik.KomikError
import com.ninonime.app.data.komik.KomikTime
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/**
 * Halaman "Daftar chapter" (Ninokuu): bilah atas (Kembali, judul, Unduh), info seri + jumlah chapter, daftar lengkap
 * (lingkaran status baca, bintang emas + BARU untuk rilis 7 hari terakhir, ✓ hijau bila tersimpan), cari nomor chapter & urutan di bawah.
 */
@Composable
fun KomikChapterList(src: String, id: String, onBack: () -> Unit, onDownload: () -> Unit, onRead: (String) -> Unit = {}) {
    var d by remember { mutableStateOf<KomikDetail?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    var chapters by remember { mutableStateOf<List<KomikChapter>>(emptyList()) }
    var loadingMore by remember { mutableStateOf(false) }
    var q by rememberSaveable { mutableStateOf("") }
    var newest by rememberSaveable { mutableStateOf(true) }
    val now = remember { System.currentTimeMillis() }
    LaunchedEffect(src, id, tick) {
        err = null
        try {
            val x = KomikApi.detail(src, id); d = x; chapters = x.chapters
            // seri panjang: sisa chapter dimuat bertahap di belakang layar
            var off = x.moreOffset
            loadingMore = off != null
            while (off != null) {
                val (c, next) = KomikApi.moreChapters(src, id, off)
                val seen = chapters.mapTo(HashSet()) { it.id }; chapters = chapters + c.filter { seen.add(it.id) }; off = next
            }
        } catch (e: KomikError) { if (d == null) err = e.message else NnToast.show("Sebagian chapter gagal dimuat.") }
        catch (e: Exception) { if (d == null) err = "Gagal memuat chapter." }
        loadingMore = false
    }
    val saved = remember(src, id, KomikDownloads.saved.size) { KomikDownloads.savedChapters(src, id) }
    val key = q.trim()
    val ordered = if (newest) chapters else chapters.asReversed()
    val shown = com.ninonime.app.data.komik.ChapterFind.filter(ordered, q)
    // tanda baca: hanya chapter yang dibuka (bukan semua di bawahnya); bookmark = terakhir dibaca di akun (sinkron dengan Ninokuu)
    LaunchedEffect(src, id, chapters.size) { KomikReadMarks.sync(src, id, chapters) }
    val readIds = KomikReadMarks.ids(src, id)
    val histCh = com.ninonime.app.data.komik.KomikLibrary.hist.firstOrNull { it.src == src && it.id == id }?.chapter
    val lastCh = remember(chapters, histCh, KomikReadMarks.version) { com.ninonime.app.data.komik.KomikReader.last(src, id, chapters)?.id }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var limit by remember(key, newest) { mutableIntStateOf(60) }      // tampil bertahap 60 per gulir agar ratusan chapter tetap ringan

    Column(Modifier.fillMaxSize().background(Nn.Bg).statusBarsPadding().imePadding()) {
        // bilah atas datar (gaya Ninokuu): ikon tanpa lingkaran, garis pemisah di bawah
        Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.align(Alignment.CenterStart).padding(start = 8.dp).size(42.dp).clip(RoundedCornerShape(50)).clickable(onClick = onBack), contentAlignment = Alignment.Center) { Icon(KomikIcons.get("back"), "Kembali", tint = Nn.Tx, modifier = Modifier.size(22.dp)) }
            Text("Daftar chapter", color = Nn.Tx, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Box(Modifier.align(Alignment.CenterEnd).padding(end = 8.dp).size(42.dp).clip(RoundedCornerShape(50)).clickable(onClick = onDownload), contentAlignment = Alignment.Center) { Icon(KomikIcons.get("download"), "Unduh chapter", tint = Nn.Tx, modifier = Modifier.size(22.dp)) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
        val x = d
        when {
            err != null -> KomikMessage(err.orEmpty(), retry = { tick++ }, mascot = true)
            x == null -> KomikLoading()
            else -> {
                val cols = if (com.ninonime.app.ui.screens.isWideWindow()) WIDE_CHAPTERS else 1
                val rows = shown.take(limit).chunked(cols)
                val curIdx = shown.indexOfFirst { it.id == lastCh }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
                    item(key = "head") {
                        Column(Modifier.padding(top = 14.dp, bottom = 8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                                Text(x.title, color = Nn.Tx, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("${chapters.size} chapter tersedia", color = Nn.Mu, fontSize = 12.sp, lineHeight = 17.sp, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.padding(start = 12.dp).width(78.dp))
                            }
                            if (lastCh != null && curIdx >= 0) {
                                val lc = shown[curIdx]
                                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Terakhir dibuka · Chapter ${lc.ch}", color = Nn.RedT, fontSize = 13.sp)
                                    Text("Temukan ↓", color = Nn.RedT, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { limit = maxOf(limit, curIdx + 12); scope.launch { listState.animateScrollToItem(curIdx / cols + 1) } }.padding(4.dp))
                                }
                            }
                            Text(
                                (if (key.isNotEmpty()) "${shown.size} hasil · " else "") + (if (newest) "Urut dari chapter terbaru" else "Urut dari chapter pertama") +
                                    (if (shown.size > limit) " · menampilkan $limit dari ${shown.size}" else "") + if (loadingMore) " · memuat sisanya…" else "",
                                color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp),
                            )
                        }
                    }
                    items(rows.size, key = { i -> "${rows[i][0].id}_$i" }) { i -> ChapterCells(rows[i], cols) { c ->
                        KomikChapterRow(c, chState(c, now, lastCh, readIds), c.ch in saved, KomikTime.ago(c.at, now)) { com.ninonime.app.data.komik.KomikReader.adopt(src, id, c); onRead(c.id) }
                    } }
                    if (shown.size > limit) item(key = "more") { LaunchedEffect(limit) { limit += 60 }; Box(Modifier.fillMaxWidth().height(1.dp)) }
                    if (shown.isEmpty()) item { KomikMessage("Chapter $key tidak ditemukan.") }
                }
                // bilah cari + urutan
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp).height(52.dp)
                        .clip(RoundedCornerShape(18.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(18.dp)).padding(start = 14.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(NnIcons.get("search", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
                    BasicTextField(
                        q, { q = it.take(8) }, singleLine = true, textStyle = TextStyle(color = Nn.Tx, fontSize = 14.sp), cursorBrush = SolidColor(Nn.Gold),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
                        decorationBox = { inner -> com.ninonime.app.ui.common.FieldBox { if (q.isEmpty()) Text("Cari chapter…", color = Nn.Mu, fontSize = 14.sp); inner() } },
                    )
                    if (q.isNotEmpty()) Icon(NnIcons.get("x", 2f), "Hapus", tint = Nn.Mu, modifier = Modifier.size(18.dp).clickable { q = "" })
                    Box(Modifier.width(1.dp).height(24.dp).background(Nn.Line))
                    Row(
                        Modifier.clip(RoundedCornerShape(12.dp)).clickable { newest = !newest }.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(KomikIcons.get(if (newest) "sortDown" else "sortUp"), null, tint = Nn.RedT, modifier = Modifier.size(16.dp))
                        Text(if (newest) "Terbaru" else "Terlama", color = Nn.RedT, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/** Status tampilan satu chapter. CUR = terakhir dibaca (bookmark), NEW = rilis baru (bintang), READ = pernah dibuka (mata), NONE = belum dibaca. */
internal enum class ChState { NONE, NEW, READ, CUR }

internal fun chState(c: KomikChapter, now: Long, cur: String?, read: Set<String>): ChState = when {
    cur != null && c.id == cur -> ChState.CUR
    KomikTime.isNew(c.at, now) -> ChState.NEW
    c.id in read -> ChState.READ
    else -> ChState.NONE
}

/**
 * Baris chapter bergaya garis waktu (sama dengan Ninokuu): garis tegak menyambung antar ikon status, garis pemisah tipis antar baris,
 * badge BARU / TERAKHIR DIBACA, ✓ hijau bila tersimpan di HP. Dipakai di Daftar chapter dan Info komik.
 */
@Composable
internal fun KomikChapterRow(c: KomikChapter, st: ChState, saved: Boolean, ago: String, onClick: () -> Unit) {
    val line = Nn.Line
    val tl = when (st) { ChState.CUR -> Nn.RedT; ChState.NEW -> Nn.Gold; ChState.READ -> Nn.Ok; else -> Nn.Mu }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .background(if (st == ChState.CUR) Color(0x14E0242B) else Color.Transparent)
            .drawBehind {
                val x = 21.dp.toPx()
                drawLine(line, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                drawLine(line, Offset(0f, size.height - .5f), Offset(size.width, size.height - .5f), 1.dp.toPx())
            }
            .clickable(onClick = onClick).padding(start = 6.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(50)).background(Nn.Bg), contentAlignment = Alignment.Center) {
            when (st) {
                ChState.CUR -> Canvas(Modifier.size(17.dp)) {            // bookmark
                    val w = size.width; val h = size.height
                    val p = Path().apply { moveTo(w * .2f, h * .08f); lineTo(w * .8f, h * .08f); lineTo(w * .8f, h * .94f); lineTo(w * .5f, h * .72f); lineTo(w * .2f, h * .94f); close() }
                    drawPath(p, tl, style = Stroke(2.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round))
                }
                ChState.NEW -> Icon(NnIcons.get("star", 2f), null, tint = tl, modifier = Modifier.size(17.dp))
                ChState.READ -> Icon(NnIcons.get("eye", 2f), null, tint = tl, modifier = Modifier.size(17.dp))
                else -> Box(Modifier.size(13.dp).clip(RoundedCornerShape(50)).border(1.5.dp, tl, RoundedCornerShape(50)))
            }
        }
        val titleColor = when (st) {
            ChState.CUR -> Nn.RedT
            ChState.READ -> Color(0xFF7D8594)
            else -> Nn.Tx
        }
        val subColor = if (st == ChState.READ) Nn.Mu.copy(alpha = 0.58f) else Nn.Mu
        Column(Modifier.weight(1f)) {
            Text(
                buildString { append(if (c.ch.isNotEmpty()) "Chapter ${c.ch}" else "Chapter"); if (c.title.isNotEmpty()) append(" · ").append(c.title) },
                color = titleColor, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (ago.isNotEmpty()) Text(ago, color = subColor, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        }
        if (st == ChState.NEW) Text("BARU", color = Nn.Gold, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x29F2B33D)).padding(horizontal = 9.dp, vertical = 3.dp))
        if (st == ChState.CUR) Text("TERAKHIR DIBACA", color = Nn.RedT, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false, modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x2EE0242B)).padding(horizontal = 9.dp, vertical = 3.dp))
        if (saved) Icon(NnIcons.get("check", 2.4f), "Tersimpan", tint = Nn.Ok, modifier = Modifier.size(16.dp))
        Icon(NnIcons.get("chev", 2f), null, tint = subColor, modifier = Modifier.size(16.dp))
    }
}
