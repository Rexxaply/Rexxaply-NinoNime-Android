package com.ninonime.desktop.ui.home

import androidx.compose.runtime.Composable
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.data.source.MetadataCache
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.ui.common.PlayPending
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch

/** Menyambungkan data ke [HomeContent]; pemuatan tetap berjalan walau halaman ditinggalkan. */
@Composable
fun HomeScreen() {
    val nav = LocalNavigator.current
    LaunchedEffect(Unit) { Boot.scope.launch { HomeModel.load() } }
    MetadataCache.version      // dibaca supaya banner menampilkan sinopsis begitu datang
    val d = HomeModel.data
    HomeContent(
        d.copy(hero = d.hero?.let { MetadataCache.hydrate(it) }), WatchHistory.shown,
        onOpen = nav::open, onPlay = { a -> nav.open(a); PlayPending.tell() }, onAll = nav::browse, onRetry = { Boot.scope.launch { HomeModel.load(force = true) } },
    )
}
