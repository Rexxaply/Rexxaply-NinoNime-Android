package com.ninonime.desktop.ui.reader

import androidx.compose.animation.core.tween
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.komik.PageStore
import com.ninonime.desktop.komik.ReadWindow
import com.ninonime.desktop.komik.Reader
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.MainButton
import com.ninonime.desktop.ui.komik.chapterName
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Semua halaman bersambung ke bawah, cocok untuk manhwa dan manhua. Ctrl + roda tetikus mengubah lebarnya. */
@Composable
internal fun ScrollPages(pages: List<String>, alone: Boolean, onTap: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val list = remember(pages) { LazyListState((Reader.page - 1).coerceIn(0, pages.size)) }
    val high = constraints.maxHeight
    val width = if (alone) maxWidth else (maxWidth * Reader.width).coerceIn(280.dp.coerceAtMost(maxWidth), maxWidth)
    val ratios = remember(pages) { mutableStateMapOf<String, Float>() }
    val usual by remember(pages) { derivedStateOf { ratios.values.sorted().let { if (it.isEmpty()) .7f else it[it.size / 2] } } }
    val px = with(LocalDensity.current) { width.roundToPx() }
    var ready by remember(pages) { mutableStateOf(false) }

    LaunchedEffect(pages, Reader.jump) { list.scrollToItem((Reader.page - 1).coerceIn(0, pages.size)); ready = true }
    LaunchedEffect(Reader.nudge) { if (ready && Reader.nudge.second != 0f) list.animateScrollBy(high * Reader.nudge.second, tween(260)) }
    LaunchedEffect(pages) {
        // halaman yang melewati tengah layar dianggap sedang dibaca
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull { it.offset <= high / 2 }?.index }.collect { i -> if (ready && i != null && i < pages.size) Reader.at(i + 1) }
    }
    LaunchedEffect(pages) { snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index == pages.size }.collect { Reader.atEnd = ready && it; if (ready && it) Reader.finish() } }
    LaunchedEffect(pages, Reader.page, px) { for (i in Reader.page..Reader.page + 3) pages.getOrNull(i)?.let { launch { PageStore.load(it, px) } } }

    LazyColumn(Modifier.fillMaxSize().then(if (alone) Modifier else Modifier.widthWheel()).pointerInput(pages) { detectTapGestures { onTap() } }, list, horizontalAlignment = Alignment.CenterHorizontally) {
        items(pages.size, key = { "${it}-${pages[it]}" }) { i -> PageView(pages[i], i + 1, width, ratios[pages[i]] ?: usual) { r -> ratios[pages[i]] = r } }
        item("akhir") { ChapterEnd() }
    }
    if (!alone) VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
}

private fun Modifier.widthWheel() = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            if (e.type == PointerEventType.Scroll && e.keyboardModifiers.isCtrlPressed) { Reader.chooseWidth(Reader.width - e.changes.first().scrollDelta.y * .04f); e.changes.forEach { it.consume() } }
        }
    }
}

/** Penutup chapter: lanjut ke berikutnya, atau pemberitahuan bahwa ini yang terbaru. */
@Composable
internal fun ChapterEnd() = Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 70.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
    val next = Reader.next
    val wait = Reader.autoNext
    var left by remember { mutableIntStateOf(0) }
    var stay by remember { mutableStateOf(false) }
    LaunchedEffect(Reader.atEnd, next?.id, wait, stay) {
        left = 0
        if (Reader.atEnd && next != null && wait > 0 && !stay) { for (i in wait downTo 1) { left = i; delay(1000) }; Reader.go(next.id, 1) }
    }
    Text(if (Reader.label.isEmpty()) "Chapter selesai" else "${chapterName(Reader.label)} selesai", fontSize = 22.sp, fontWeight = FontWeight.Bold)
    if (next != null) MainButton("Lanjut ${chapterName(next.ch).replaceFirstChar { it.lowercase() }}", icon = "read") { Reader.go(next.id, 1) }
    else Text("Ini chapter terbaru.", fontSize = 14.5.sp, color = Nn.Mu)
    if (left > 0) LinkText("Terbuka sendiri dalam $left detik. Batalkan") { stay = true }
    LinkText(if (ReadWindow.on) "Tutup mode baca fokus" else "Kembali ke halaman komik") { Reader.close() }
}
