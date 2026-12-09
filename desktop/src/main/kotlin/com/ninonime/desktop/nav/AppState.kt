package com.ninonime.desktop.nav

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.ninonime.desktop.data.Category

sealed interface Route {
    data object Home : Route
    data class Browse(val category: Category) : Route
    data object Schedule : Route
    data object Search : Route
    data object Account : Route
    data class Detail(val id: String) : Route
}

/** Status navigasi + shell. Satu instance per jendela. */
class AppState {
    val stack = mutableStateListOf<Route>(Route.Home)
    val current: Route get() = stack.last()

    /** Menu sidebar yang disorot: untuk Detail, ikut halaman asalnya. */
    val section: Route get() = stack.lastOrNull { it !is Route.Detail } ?: Route.Home

    var sidebarExpanded by mutableStateOf(true)
    var query by mutableStateOf("")
    val searchFocus = FocusRequester()
    var clearFocus: (() -> Unit)? = null

    fun root(route: Route) { stack.clear(); stack.add(route) }
    fun open(id: String) { stack.add(Route.Detail(id)) }
    fun back(): Boolean = if (stack.size > 1) { stack.removeAt(stack.lastIndex); true } else false

    /** Ketik di kolom cari atas: otomatis buka halaman Pencarian. */
    fun search(q: String) {
        query = q
        if (q.isNotBlank() && current !is Route.Search) stack.add(Route.Search)
    }

    /** Pintasan global: Ctrl+K cari, Ctrl+B sidebar, Esc / Alt+← kembali. */
    fun onKey(e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown) return false
        return when {
            e.isCtrlPressed && e.key == Key.K -> { runCatching { searchFocus.requestFocus() }; true }
            e.isCtrlPressed && e.key == Key.B -> { sidebarExpanded = !sidebarExpanded; true }
            e.key == Key.Escape -> { clearFocus?.invoke(); back() }
            e.isAltPressed && e.key == Key.DirectionLeft -> back()
            else -> false
        }
    }
}
