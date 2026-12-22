package com.ninonime.desktop.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isBackPressed
import androidx.compose.ui.input.pointer.pointerInput
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.ui.account.AccountScreen
import com.ninonime.desktop.ui.detail.DetailScreen
import com.ninonime.desktop.ui.home.HomeScreen
import com.ninonime.desktop.ui.search.SearchScreen
import com.ninonime.desktop.ui.soon.SoonScreen

/** Kerangka: bilah atas, menu (samping atau bawah menurut lebar jendela), dan halaman yang sedang dibuka. */
@Composable
fun AppShell(nav: Navigator) = CompositionLocalProvider(LocalNavigator provides nav) { ShellFrame(nav) { Pages(nav) } }

@Composable
internal fun ShellFrame(nav: Navigator, page: @Composable () -> Unit) {
    val m = LocalMetrics.current
    Column(Modifier.fillMaxSize().mouseBack(nav)) {
        TopBar()
        Row(Modifier.fillMaxWidth().weight(1f)) {
            if (!m.compact) SideNav()
            Box(Modifier.weight(1f)) { page() }
        }
        if (m.compact) BottomNav()
    }
}

/** Tombol kembali di sisi tetikus. */
private fun Modifier.mouseBack(nav: Navigator) = pointerInput(nav) {
    awaitPointerEventScope {
        while (true) { val e = awaitPointerEvent(); if (e.type == PointerEventType.Press && e.buttons.isBackPressed) nav.back() }
    }
}

@Composable
private fun Pages(nav: Navigator) {
    // posisi gulir dan baris tiap halaman kembali seperti semula saat dibuka lagi; yang sudah ditutup dibuang
    val holder = rememberSaveableStateHolder()
    var kept by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(nav.stack) {
        val now = nav.stack.mapTo(HashSet()) { it.key() }
        (kept - now).filter { it.startsWith("info") }.forEach { holder.removeState(it) }
        kept = kept + now
    }
    val route = nav.current
    holder.SaveableStateProvider(route.key()) {
        when (route) {
            Route.Home -> HomeScreen()
            Route.Search -> SearchScreen()
            Route.Account -> AccountScreen()
            Route.Schedule -> SoonScreen("cal", "Jadwal")
            Route.Favorites -> SoonScreen("heart", "Favorit")
            is Route.Detail -> DetailScreen(route.anime)
        }
    }
}

private fun Route.key(): String = if (this is Route.Detail) "info-${anime.id}" else toString()
