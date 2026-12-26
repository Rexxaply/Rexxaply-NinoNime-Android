package com.ninonime.desktop.ui.download

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.download.DlSnap
import com.ninonime.app.data.download.DownloadPop
import com.ninonime.app.data.download.PopState
import com.ninonime.app.ui.download.DownloadPopCard
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.nav.SettingPage
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.favorites.FavoritesView
import kotlinx.coroutines.delay

/** Yang terakhir ditampilkan; dipakai selama kartunya memudar dan untuk tahu apa yang baru selesai. */
internal object PopLast { var snap by mutableStateOf<DlSnap?>(null) }

/** Mengikuti antrean unduhan selama aplikasi terbuka, juga saat halamannya tertutup pemutar atau pembaca. */
@Composable
fun PopWatch() {
    LaunchedEffect(Unit) {
        snapshotFlow { DownloadPop.anime() to DownloadPop.animeLive() }.collect { (now, live) ->
            if (now != null) PopLast.snap = now
            DownloadPop.seen(live, PopLast.snap?.takeIf { live.isEmpty() }?.let(DownloadPop::ended))
        }
    }
    val st = DownloadPop.state
    LaunchedEffect(st.turn, st.expanded) { if (st.expanded) { delay(PopState.OPEN_MS); DownloadPop.collapse() } }
    LaunchedEffect(DownloadPop.ending) { if (DownloadPop.ending != null) { delay(PopState.END_MS); DownloadPop.endingShown() } }
}

/** Pop-up unduhan di pojok kanan bawah halaman. Di halaman Unduhan dan tab Unduhan di Favorit progresnya sudah terlihat, jadi disembunyikan. */
@Composable
fun PopHost(modifier: Modifier = Modifier) {
    val nav = LocalNavigator.current
    val m = LocalMetrics.current
    val page = Route.Settings(SettingPage.DOWNLOADS)
    val listed = nav.current == page || nav.current == Route.Favorites && FavoritesView.tab == 2
    val now = DownloadPop.anime() ?: DownloadPop.ending
    val origin = TransformOrigin(1f, 1f)
    AnimatedVisibility(
        now != null && !DownloadPop.state.dismissed && !listed, modifier.padding(16.dp),
        enter = fadeIn(spring(stiffness = 420f)) + slideInVertically(spring(.82f, 320f)) { it / 2 } + scaleIn(spring(.82f, 320f), .9f, origin),
        exit = fadeOut(spring(stiffness = 520f)) + slideOutVertically(spring(1f, 420f)) { it / 2 } + scaleOut(spring(1f, 420f), .94f, origin),
    ) {
        val s = now ?: PopLast.snap ?: return@AnimatedVisibility
        DownloadPopCard(s, DownloadPop.state.expanded, (m.width - m.sideNav - 32f).dp, onOpen = { DownloadPop.collapse(); nav.go(page) }, onClose = { DownloadPop.dismiss() }) { Cover(s.cover, null, 74f, it) }
    }
}
