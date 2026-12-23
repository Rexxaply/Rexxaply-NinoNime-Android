package com.ninonime.desktop.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.komik.ReadWindow
import com.ninonime.desktop.komik.Reader
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.komik.chapterName
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Isi jendela baca: halaman komik saja. Bilahnya muncul saat kursor di tepi atas atau bawah; saat terkunci hanya ada tombol buka kunci. [drag] menggeser jendelanya. */
@Composable
internal fun ReadingScreen(drag: Modifier = Modifier) {
    var near by remember { mutableStateOf(false) }
    val pages = Reader.pages
    // selalu sembunyi sendiri, juga setelah kuncinya baru dipasang atau dibuka
    LaunchedEffect(pages, Reader.bars) { if (pages != null && Reader.bars) { delay(2200); Reader.bars = false } }
    var hint by remember { mutableStateOf(false) }
    LaunchedEffect(ReadWindow.locked) { hint = ReadWindow.locked; delay(1800); hint = false }
    val shown = !ReadWindow.locked && (Reader.bars || near || Reader.chapters || pages == null)
    Box(Modifier.fillMaxSize().background(Color(0xFF07090D)).edges { near = it }) {
        Box(Modifier.fillMaxSize().then(drag)) { ReaderPages(alone = true) }
        if (!ReadWindow.locked) ReadLine(Modifier.align(Alignment.BottomStart))
        AnimatedVisibility(shown, Modifier.align(Alignment.TopCenter), enter = slideInVertically { -it }, exit = slideOutVertically { -it }) { ReadingTop(drag) }
        AnimatedVisibility(shown && pages != null, Modifier.align(Alignment.BottomCenter), enter = slideInVertically { it }, exit = slideOutVertically { it }) { ReadingBottom() }
        AnimatedVisibility(ReadWindow.locked && (near || hint), Modifier.align(Alignment.TopEnd).padding(10.dp), enter = fadeIn(), exit = fadeOut()) {
            IconBtn("unlock", "Buka kunci", Modifier.background(Shade, CircleShape), Nn.Gold) { ReadWindow.lock() }
        }
        AnimatedVisibility(Reader.chapters, Modifier.align(Alignment.CenterEnd), enter = slideInHorizontally { it }, exit = slideOutHorizontally { it }) { ChapterPanel(Modifier.widthIn(max = 380.dp).fillMaxWidth()) }
    }
}

@Composable
private fun ReadingTop(drag: Modifier) = Row(Modifier.fillMaxWidth().background(Shade).then(drag).padding(horizontal = 6.dp, vertical = 5.dp), Arrangement.spacedBy(1.dp), Alignment.CenterVertically) {
    IconBtn("dock", "Kembali ke dalam NinoNime", size = 38.dp) { ReadWindow.back() }
    Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
        Text(Reader.info?.title.orEmpty(), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(chapterName(Reader.label), fontSize = 12.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    IconBtn("list", "Daftar chapter", tint = if (Reader.chapters) Nn.RedT else Nn.Tx, size = 38.dp) { Reader.chapters = !Reader.chapters }
    IconBtn("pin", if (ReadWindow.pinned) "Jangan selalu di atas" else "Selalu di atas", tint = if (ReadWindow.pinned) Nn.Gold else Nn.Tx, size = 38.dp) { ReadWindow.pin() }
    IconBtn("lock", "Kunci, tampilkan komiknya saja", size = 38.dp) { ReadWindow.lock() }
    IconBtn("x", "Tutup mode baca fokus", size = 38.dp) { Reader.close() }
}

/** Chapter sebelah di kedua ujung, posisi halaman di tengah. */
@Composable
private fun ReadingBottom() {
    val n = Reader.pages?.size ?: return
    var held by remember(n) { mutableStateOf<Float?>(null) }
    fun pageAt(v: Float) = 1 + (v * (n - 1)).roundToInt()
    val at = held ?: if (n > 1) (Reader.page - 1f) / (n - 1) else 1f
    Row(Modifier.fillMaxWidth().background(Shade).padding(horizontal = 6.dp, vertical = 5.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        val before = Reader.previous; val after = Reader.next
        IconBtn("back", "Chapter sebelumnya", size = 38.dp, enabled = before != null) { before?.let { Reader.go(it.id, 1) } }
        Slide(at, "Halaman", Modifier.weight(1f), { held = null; Reader.turnTo(pageAt(it)) }) { held = it }
        Text("${pageAt(at)} / $n", Modifier.padding(start = 6.dp), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        IconBtn("chev", "Chapter berikutnya", size = 38.dp, enabled = after != null) { after?.let { Reader.go(it.id, 1) } }
    }
}
