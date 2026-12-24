package com.ninonime.desktop.ui.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.data.source.samehadaku.SearchLogic
import com.ninonime.desktop.boot.Boot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

data class SearchKey(val category: ContentCategory, val text: String, val type: String)

/** Hasil satu pencarian. [items] null = masih dimuat (atau gagal bila [failed]). */
class SearchResult(val key: SearchKey) {
    var items by mutableStateOf<List<Anime>?>(null)
    var more by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var failed by mutableStateOf(false)
    private var page = 0

    /** Memuat halaman berikutnya; dipanggil lagi saat gulir mendekati ujung atau lewat "Coba lagi". */
    fun next(): Job? {
        if (loading || page > 0 && !more) return null
        loading = true; failed = false
        return Boot.scope.launch {
            try {
                val source = SourceRegistry.forCategory(key.category)
                val old = items.orEmpty(); var merged = old
                // daftar satu jenis: halaman yang tidak menambah judul baru dilewati, dan daftarnya baru habis bila katalognya memang habis
                val listed = SourceRegistry.typeListed(key.category, key.text, key.type)
                var tries = if (listed) 4 else 1
                do {
                    val r = SourceRegistry.searchGenres(key.category, key.text, key.type, "", "popular", emptyList(), page + 1)
                    merged = SearchLogic.mergePages(merged, r.items, { it.title }, { it.id }, { source?.searchRank(it) ?: 0 }).distinctBy { it.id }
                    page++; more = r.next
                } while (r.next && merged.size == old.size && --tries > 0)
                more = more && (listed || merged.size > old.size); items = merged
            } catch (e: CancellationException) { throw e } catch (e: Exception) { failed = true } finally { loading = false }
        }
    }
}

/** Beberapa pencarian terakhir diingat, supaya kembali dari Info tidak memuat ulang. */
object SearchModel {
    private val memory = object : LinkedHashMap<SearchKey, SearchResult>(16, .75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<SearchKey, SearchResult>?) = size > 20
    }
    fun of(key: SearchKey): SearchResult = memory.getOrPut(key) { SearchResult(key) }
}
