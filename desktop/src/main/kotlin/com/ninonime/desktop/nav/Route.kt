package com.ninonime.desktop.nav

import com.ninonime.app.data.Anime

sealed interface Route {
    data object Home : Route
    data object Schedule : Route
    data object Search : Route
    data object Favorites : Route
    data object Account : Route
    /** Hubungkan HP. */
    data object Phone : Route
    data class Settings(val page: SettingPage) : Route
    /** Top Leaderboard. */
    data object Leaders : Route
    /** Semua diskusi, dan satu utasnya ([id] = nomor komentar utamanya). */
    data object Discuss : Route
    data class Thread(val id: Long) : Route
    /** Ninokuu; bagian yang dibuka diingat di [com.ninonime.desktop.komik.Comics.tab]. */
    data object Comics : Route
    /** [fromAnime] = dibuka dari Info animenya, yang berada tepat di bawah halaman ini. */
    data class Comic(val src: String, val id: String, val title: String = "", val cover: String = "", val fromAnime: Boolean = false) : Route
    /** [fromComic] = dibuka lewat "Tonton Animenya"; halaman komiknya tepat di bawah. */
    data class Detail(val anime: Anime, val fromComic: Boolean = false) : Route
    /** Satu karakter, atau satu pengisi suara bila [voice]; [id] dari AniList. */
    data class Person(val voice: Boolean, val id: Int) : Route
    /** Satu koleksi buatan sendiri. */
    data class AnimeList(val id: Long) : Route
    /** Rekap sebulan; [friend] = username yang langsung dibandingkan. */
    data class Recap(val friend: String = "") : Route
    /** Peta jalan fitur. */
    data object Roadmap : Route
    /** Halaman "Lihat semua"; [kind] = jenis daftar di SourceRegistry.browse, [q] = nama genre atau kode negara. */
    data class Browse(val kind: String, val q: String = "") : Route

    /** Gambar halamannya sampai ke balik bilah atas. */
    val behindBar: Boolean get() = this == Home || this is Browse && kind == "drama"
}

/** Halaman di bawah Akun. */
enum class SettingPage { PROFILE, LOOKS, SECURITY, LEVEL, DOWNLOADS, DISPLAY, DATA, ABOUT, PRIVACY, TERMS }

/** Menu utama; urutan dan namanya sama dengan aplikasi HP. */
enum class Tab(val route: Route, val icon: String, val label: String) {
    HOME(Route.Home, "home", "Beranda"),
    SCHEDULE(Route.Schedule, "schedule", "Jadwal"),
    SEARCH(Route.Search, "search", "Cari"),
    FAVORITES(Route.Favorites, "favorite", "Favorit"),
    ACCOUNT(Route.Account, "account", "Akun"),
}
