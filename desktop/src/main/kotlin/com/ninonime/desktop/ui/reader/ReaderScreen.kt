package com.ninonime.desktop.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.komik.ReadMode
import com.ninonime.desktop.komik.ReadWindow
import com.ninonime.desktop.komik.Reader
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Notice
import kotlinx.coroutines.delay

internal const val EDGE = 84      // dp dari tepi atas dan bawah yang memunculkan bilah

/** Pembaca komik setinggi jendela. Bilahnya sembunyi sendiri dan muncul saat kursor mendekati tepi atau halamannya diklik. */
@Composable
fun ReaderScreen() {
    var near by remember { mutableStateOf(false) }
    val pages = Reader.pages
    LaunchedEffect(pages) { if (pages != null && Reader.autoHide) { delay(2200); Reader.bars = false } }
    val shown = Reader.bars || near || Reader.chapters || pages == null
    Box(Modifier.fillMaxSize().background(Color(0xFF07090D)).edges { near = it }) {
        ReaderPages()
        ReadLine(Modifier.align(Alignment.BottomStart))
        AnimatedVisibility(shown, Modifier.align(Alignment.TopCenter), enter = slideInVertically { -it }, exit = slideOutVertically { -it }) { ReaderTop(Modifier) }
        AnimatedVisibility(shown && pages != null, Modifier.align(Alignment.BottomCenter), enter = slideInVertically { it }, exit = slideOutVertically { it }) { ReaderBottom(Modifier) }
        AnimatedVisibility(Reader.chapters, Modifier.align(Alignment.CenterEnd), enter = slideInHorizontally { it }, exit = slideOutHorizontally { it }) { ChapterPanel(Modifier.widthIn(max = 380.dp).fillMaxWidth()) }
    }
}

/** Isi chapter tanpa bilah apa pun; dipakai pembaca di aplikasi dan jendela baca. [alone] = halamannya selebar jendela. */
@Composable
internal fun ReaderPages(alone: Boolean = false) {
    val error = Reader.error; val pages = Reader.pages
    val tap = { if (!ReadWindow.locked) { Reader.bars = !Reader.bars; Reader.chapters = false } }
    when {
        error != null -> Box(Modifier.fillMaxSize(), Alignment.Center) { Notice("Chapter belum bisa dibuka", error, icon = "refresh", action = "Coba lagi", onAction = Reader::retry) }
        pages == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(Modifier.size(34.dp), Nn.Red, 3.dp) }
        else -> key(Reader.chapterId, Reader.mode == ReadMode.SCROLL) { if (Reader.mode == ReadMode.SCROLL) ScrollPages(pages, alone, tap) else TurnPages(pages, Reader.mode == ReadMode.SPREAD, tap) }
    }
}

/** Garis tipis di dasar layar: sejauh mana chapter ini sudah dibaca. */
@Composable
internal fun ReadLine(modifier: Modifier) { Reader.pages?.let { Box(modifier.fillMaxWidth(Reader.page.toFloat() / it.size.coerceAtLeast(1)).height(3.dp).background(Nn.Red)) } }

internal fun Modifier.edges(onNear: (Boolean) -> Unit) = pointerInput(Unit) {
    awaitPointerEventScope {
        var was = false
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            val y = e.changes.first().position.y; val edge = EDGE.dp.toPx()
            // setelah muncul, bilahnya bertahan selama kursor masih di atasnya
            val now = e.type != PointerEventType.Exit && (y < edge || y > size.height - edge * if (was) 1.7f else 1f)
            if (now != was) { was = now; onNear(now) }
        }
    }
}
