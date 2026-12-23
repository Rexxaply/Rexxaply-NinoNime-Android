package com.ninonime.desktop.ui.komik

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.ninonime.desktop.boot.Fresh
import com.ninonime.desktop.komik.ComicTab
import com.ninonime.desktop.komik.Comics

/** Ninokuu di dalam NinoNime PC: akun, koleksi, dan riwayatnya sama dengan Mode Baca di HP. */
@Composable
fun ComicsScreen() {
    LaunchedEffect(Fresh.tick) { Comics.start() }
    ComicPage { t -> when (t) { ComicTab.HOME -> HomePane(); ComicTab.FIND -> FindPane(); ComicTab.SHELF -> ShelfPane(); ComicTab.PAST -> PastPane() } }
}

@Composable
internal fun ComicPage(pane: @Composable (ComicTab) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        ComicTop()
        AnimatedContent(Comics.tab, Modifier.fillMaxWidth().weight(1f), transitionSpec = {
            val way = if (targetState > initialState) 1 else -1
            (fadeIn(tween(260, 60)) + slideInHorizontally(tween(340)) { way * it / 14 }) togetherWith (fadeOut(tween(130)) + slideOutHorizontally(tween(240)) { -way * it / 20 })
        }) { pane(it) }
    }
}
