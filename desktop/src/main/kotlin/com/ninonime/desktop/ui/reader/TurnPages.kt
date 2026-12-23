package com.ninonime.desktop.ui.reader

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import com.ninonime.desktop.komik.PageStore
import com.ninonime.desktop.komik.Reader
import kotlinx.coroutines.launch

/** Satu atau dua halaman setinggi layar, seperti membuka buku. Klik sisi kiri atau kanan untuk membalik, tengah untuk memunculkan bilah. */
@Composable
internal fun TurnPages(pages: List<String>, two: Boolean, onTap: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val ratios = remember(pages) { mutableStateMapOf<Int, Float>() }
    val wide = maxWidth; val high = maxHeight
    val px = with(LocalDensity.current) { (high * .7f).roundToPx() }
    val now by rememberUpdatedState(onTap)
    LaunchedEffect(pages, Reader.page, two, high) {
        val by = if (two) 2 else 1;
        for (i in Reader.page - 1 + by until Reader.page - 1 + by + 3) pages.getOrNull(i)?.let { launch { PageStore.load(it, px) } }
        if (Reader.page - 1 + by >= pages.size) Reader.finish()
    }
    Box(Modifier.fillMaxSize().pageWheel().pointerInput(pages) {
        detectTapGestures { p ->
            val x = p.x / size.width
            if (x in .34f.rangeTo(.66f)) now() else Reader.turn((x > .5f) != Reader.rtl)
        }
    }) {
        AnimatedContent(Reader.page, Modifier.fillMaxSize(), transitionSpec = {
            val way = if ((targetState > initialState) != Reader.rtl) 1 else -1
            (fadeIn(tween(180)) + slideInHorizontally(tween(260)) { way * it / 10 }) togetherWith (fadeOut(tween(120)) + slideOutHorizontally(tween(220)) { -way * it / 14 })
        }) { at ->
            val shown = (if (two) listOf(at, at + 1) else listOf(at)).filter { it <= pages.size }.let { if (Reader.rtl) it.asReversed() else it }
            Row(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterVertically) {
                shown.forEach { n ->
                    val r = ratios[n] ?: .7f
                    val w = minOf(high * r, wide / shown.size)
                    PageView(pages[n - 1], n, w, r) { ratios[n] = it }
                }
            }
        }
    }
}

/** Satu putaran roda = satu balikan, bukan banyak sekaligus. */
private fun Modifier.pageWheel() = pointerInput(Unit) {
    awaitPointerEventScope {
        var last = 0L
        while (true) {
            val e = awaitPointerEvent()
            if (e.type != PointerEventType.Scroll) continue
            val d = e.changes.first().scrollDelta.y; val t = System.currentTimeMillis()
            if (d != 0f && t - last > 220) { last = t; Reader.turn(d > 0) }
        }
    }
}
