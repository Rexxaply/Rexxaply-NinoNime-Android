package com.ninonime.desktop.nav

import com.ninonime.app.data.Anime

sealed interface Route {
    data object Home : Route
    data object Schedule : Route
    data object Search : Route
    data object Favorites : Route
    data object Account : Route
    data class Detail(val anime: Anime) : Route
    /** Halaman "Lihat semua"; [kind] = jenis daftar di SourceRegistry.browse, [q] = nama genre atau kode negara. */
    data class Browse(val kind: String, val q: String = "") : Route
}

/** Menu utama; urutan dan namanya sama dengan aplikasi HP. */
enum class Tab(val route: Route, val icon: String, val label: String) {
    HOME(Route.Home, "home", "Beranda"),
    SCHEDULE(Route.Schedule, "schedule", "Jadwal"),
    SEARCH(Route.Search, "search", "Cari"),
    FAVORITES(Route.Favorites, "favorite", "Favorit"),
    ACCOUNT(Route.Account, "account", "Akun"),
}
