package com.ninonime.desktop.ui.drama

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.player.Player
import kotlinx.coroutines.launch

@Composable
fun DramaScreen() {
    val nav = LocalNavigator.current
    LaunchedEffect(Unit) { Boot.scope.launch { DramaModel.load() } }
    DramaContent(DramaModel.data, nav::open, { Player.watch(it) }, nav::browse) { Boot.scope.launch { DramaModel.load(force = true) } }
}
