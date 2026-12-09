package com.ninonime.desktop

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import com.ninonime.desktop.nav.AppState
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.theme.DesktopTheme
import com.ninonime.desktop.theme.NinoColors
import com.ninonime.desktop.ui.account.AccountScreen
import com.ninonime.desktop.ui.browse.BrowseScreen
import com.ninonime.desktop.ui.browse.ScheduleScreen
import com.ninonime.desktop.ui.detail.DetailScreen
import com.ninonime.desktop.ui.home.HomeScreen
import com.ninonime.desktop.ui.search.SearchScreen
import com.ninonime.desktop.ui.shell.Sidebar
import com.ninonime.desktop.ui.shell.TopBar

@Composable
fun App(state: AppState) {
    val focus = LocalFocusManager.current
    SideEffect { state.clearFocus = { focus.clearFocus() } }
    DesktopTheme {
        Row(Modifier.fillMaxSize().background(NinoColors.Bg)) {
            Sidebar(state)
            Column(Modifier.weight(1f).fillMaxHeight()) {
                TopBar(state)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Crossfade(state.current, animationSpec = tween(160)) { route ->
                        when (route) {
                            Route.Home -> HomeScreen(state)
                            is Route.Browse -> BrowseScreen(state, route.category)
                            Route.Schedule -> ScheduleScreen(state)
                            Route.Search -> SearchScreen(state)
                            Route.Account -> AccountScreen()
                            is Route.Detail -> DetailScreen(state, route.id)
                        }
                    }
                }
            }
        }
    }
}
