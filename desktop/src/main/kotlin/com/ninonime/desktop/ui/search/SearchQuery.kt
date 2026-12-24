package com.ninonime.desktop.ui.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.ContentCategory

/** Yang sedang dicari. Satu kata kunci untuk semua kategori; jenisnya diingat per kategori. */
object SearchQuery {
    var text by mutableStateOf("")
    var category by mutableStateOf(ContentCategory.ANIME)
    private val types = mutableStateMapOf<ContentCategory, String>()
    var type: String
        get() = types[category].orEmpty()
        set(v) { types[category] = v }

    /** (nilai untuk server, tulisan di tombol), sama dengan halaman Cari di HP. */
    fun typesOf(c: ContentCategory): List<Pair<String, String>> = when (c) {
        ContentCategory.DRAMA -> listOf("" to "Semua", "Series" to "Series", "Movie" to "Film")
        ContentCategory.ANIME -> listOf("" to "Semua", "TV" to "TV", "BD" to "BD", "Movie" to "Movie", "OVA" to "OVA", "ONA" to "ONA", "Special" to "Special")
        else -> listOf("" to "Semua", "TV" to "TV", "Movie" to "Movie", "ONA" to "ONA")
    }
}
