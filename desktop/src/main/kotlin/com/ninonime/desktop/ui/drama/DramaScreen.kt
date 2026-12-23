package com.ninonime.desktop.ui.drama

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.ui.common.PlayPending
import kotlinx.coroutines.launch

@Composable
fun DramaScreen() {
    val nav = LocalNavigator.current
    LaunchedEffect(Unit) { Boot.scope.launch { DramaModel.load() } }
    DramaContent(DramaModel.data, nav::open, { nav.open(it); PlayPending.tell() }, nav::browse) { Boot.scope.launch { DramaModel.load(force = true) } }
}
