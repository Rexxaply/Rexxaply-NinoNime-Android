package com.ninonime.desktop.data

enum class Category(val label: String) { ANIME("Anime"), DONGHUA("Donghua"), DRAMA("Drama") }

/**
 * Satu judul di katalog. [posterUrl]/[backdropUrl] null = UI menggambar gradient mock dari [hue]
 * (Fase 1 belum memuat gambar dari jaringan).
 */
data class Title(
    val id: String,
    val name: String,
    val category: Category,
    val year: Int,
    val rating: Double,
    val genres: List<String>,
    val status: String,
    val synopsis: String,
    val episodeCount: Int,
    val hue: Float,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    /** 0..1 untuk baris "Lanjut Menonton"; null = belum ditonton. */
    val progress: Float? = null,
)

data class Episode(val number: Int, val name: String, val duration: String)

data class TitleDetail(
    val title: Title,
    val episodes: List<Episode>,
    val servers: List<String>,
    val qualities: List<String>,
)

data class HomeFeed(
    val hero: Title?,
    val continueWatching: List<Title>,
    val hot: List<Title>,
    val latest: List<Title>,
    val explore: List<Title>,
) {
    val isEmpty: Boolean get() = hero == null && continueWatching.isEmpty() && hot.isEmpty() && latest.isEmpty() && explore.isEmpty()
}

data class ScheduleEntry(val title: Title, val time: String)
data class ScheduleDay(val day: String, val isToday: Boolean, val entries: List<ScheduleEntry>)
