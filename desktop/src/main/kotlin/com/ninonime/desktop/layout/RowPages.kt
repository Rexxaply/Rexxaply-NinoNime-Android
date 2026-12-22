package com.ninonime.desktop.layout

/** Halaman pada baris kartu: [want] dibatasi ke halaman yang ada, dan halaman terakhir tetap penuh. */
data class RowPages(val total: Int, val perPage: Int, private val want: Int) {
    val last = if (total <= perPage) 0 else (total - 1) / perPage
    val page = want.coerceIn(0, last)
    /** Kartu pertama yang tampil. */
    val first = (page * perPage).coerceAtMost((total - perPage).coerceAtLeast(0))
}
