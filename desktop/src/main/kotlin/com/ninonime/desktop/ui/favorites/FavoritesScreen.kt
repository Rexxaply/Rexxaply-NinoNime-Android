package com.ninonime.desktop.ui.favorites

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.ninonime.app.data.Library
import com.ninonime.app.data.WatchHistory
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.boot.Fresh
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Tab
import com.ninonime.desktop.player.Player
import kotlinx.coroutines.launch

@Composable
fun FavoritesScreen() {
    val nav = LocalNavigator.current
    LaunchedEffect(Fresh.tick) { WatchHistory.ensure(); FavoritesModel.load() }
    LaunchedEffect(Library.shown?.map { it.id }) { if (Library.shown != null) FavoritesModel.fill() }
    FavoritesContent(
        FavoritesModel.rows, Library.failed, WatchHistory.shown,
        onOpen = nav::open, onPlay = { Player.watch(it) }, onForget = { WatchHistory.remove(it) }, onExplore = { nav.open(Tab.HOME) }, onRetry = { Boot.scope.launch { FavoritesModel.load() } },
    )
}
