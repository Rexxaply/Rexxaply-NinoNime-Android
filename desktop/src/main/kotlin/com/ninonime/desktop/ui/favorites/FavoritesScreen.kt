package com.ninonime.desktop.ui.favorites

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Tab
import kotlinx.coroutines.launch

@Composable
fun FavoritesScreen() {
    val nav = LocalNavigator.current
    var filter by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { FavoritesModel.load() }
    FavoritesContent(FavoritesModel.items, FavoritesModel.failed, filter, { filter = it }, nav::open, { nav.open(Tab.HOME) }) { Boot.scope.launch { FavoritesModel.load() } }
}
