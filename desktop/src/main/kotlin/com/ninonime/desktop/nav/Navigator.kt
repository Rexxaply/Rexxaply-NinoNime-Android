package com.ninonime.desktop.nav

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeCache

/** Tumpukan halaman. Menu utama selalu di dasar; Info ditumpuk di atasnya. */
class Navigator {
    var stack by mutableStateOf<List<Route>>(listOf(Route.Home))
        private set
    val current: Route get() = stack.last()
    val tab: Tab get() = Tab.entries.firstOrNull { it.route == stack.first() } ?: Tab.HOME
    val canBack: Boolean get() = stack.size > 1 || stack.first() != Route.Home

    /** Naik tiap kolom cari diminta aktif (Ctrl+K). */
    var searchFocus by mutableIntStateOf(0)
        private set

    fun open(t: Tab) { stack = listOf(t.route) }

    fun open(a: Anime) {
        if (a.id == 0) return
        AnimeCache.put(a)
        if ((current as? Route.Detail)?.anime?.id != a.id) stack = (stack + Route.Detail(a)).let { if (it.size > MAX) listOf(it.first()) + it.takeLast(MAX - 1) else it }
    }

    /** true bila ada yang ditutup. */
    fun back(): Boolean {
        if (!canBack) return false
        stack = if (stack.size > 1) stack.dropLast(1) else listOf(Route.Home)
        return true
    }

    fun search() { if (current != Route.Search) open(Tab.SEARCH); searchFocus++ }

    private companion object { const val MAX = 12 }
}
