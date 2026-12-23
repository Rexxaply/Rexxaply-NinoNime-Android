package com.ninonime.desktop.ui.favorites

import com.ninonime.app.data.AirState
import com.ninonime.app.data.Anime
import com.ninonime.app.data.EpSummary
import com.ninonime.app.data.SavedItem

/** Satu judul di Koleksi: simpanannya, data lengkapnya, ringkasan episode, dan keadaan tayangnya (null = belum diketahui). */
class SavedRow(val saved: SavedItem, val anime: Anime, val ep: EpSummary?, val air: AirState?) {
    val isNew: Boolean get() = ep?.rows?.firstOrNull()?.isNew == true
}

enum class SavedFilter(val label: String) {
    ALL("Semua"), ONGOING("Ongoing"), DONE("Tamat");

    /** Yang keadaan tayangnya belum diketahui hanya muncul di Semua. */
    fun fits(r: SavedRow) = when (this) { ALL -> true; ONGOING -> r.air == AirState.ONGOING || r.air == AirState.DITUNDA; DONE -> r.air == AirState.TAMAT }
}

enum class SavedSort(val label: String) { NEW("New Update"), SAVED("Terbaru disimpan"), TITLE("Judul A–Z"), SCORE("Skor tertinggi") }

/** Saringan, urutan, dan pembagian Koleksi; aturannya sama dengan tab Favorit di HP. */
object Collection {
    class Group(val title: String, val rows: List<SavedRow>)

    fun groups(rows: List<SavedRow>, filter: SavedFilter, sort: SavedSort, query: String): List<Group> {
        val q = query.trim()
        val shown = rows.filter { filter.fits(it) && (q.isEmpty() || it.anime.title.contains(q, true) || it.anime.alt.contains(q, true)) }
        val sorted = when (sort) {
            SavedSort.NEW -> shown.sortedBy { it.ep?.rows?.firstOrNull()?.ageH ?: Long.MAX_VALUE }      // yang waktu rilisnya tidak diketahui di akhir
            SavedSort.SAVED -> shown.sortedByDescending { it.saved.addedAt }
            SavedSort.TITLE -> shown.sortedBy { it.anime.title.lowercase() }
            SavedSort.SCORE -> shown.sortedByDescending { it.anime.score ?: -1.0 }
        }
        return listOf(
            Group("Ongoing", sorted.filter(SavedFilter.ONGOING::fits)), Group("Tamat", sorted.filter(SavedFilter.DONE::fits)),
            Group("Lainnya", sorted.filter { it.air == null || it.air == AirState.OTHER }),
        ).filter { it.rows.isNotEmpty() }
    }
}
