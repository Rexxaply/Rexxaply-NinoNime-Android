package com.ninonime.desktop.ui.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.source.ProgressiveSearch
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.data.source.samehadaku.SearchLogic
import com.ninonime.desktop.boot.Boot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

data class SearchKey(val category: ContentCategory, val text: String, val type: String)

/** Hasil satu pencarian. [items] null = masih dimuat (atau gagal bila [failed]). [steps] = halaman pertama, bertahap; diganti hanya di pengujian. */
class SearchResult(
    val key: SearchKey,
    private val steps: () -> Flow<ProgressiveSearch.Step<Anime>> = { SourceRegistry.searchSteps(key.category, key.text, key.type, "", "popular", emptyList()) },
) {
    var items by mutableStateOf<List<Anime>?>(null)
    var more by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var failed by mutableStateOf(false)
    private var page = 0
    /** Semua sumber sudah menjawab (atau tidak ditunggu lagi); false = pencariannya dilanjutkan saat halamannya dibuka lagi. */
    private var done = false
    /** Halaman berikutnya sudah diminta: jawaban halaman pertama yang menyusul tidak dipakai lagi. */
    private var paging = false
    private val listed get() = SourceRegistry.typeListed(key.category, key.text, key.type)

    /**
     * Halaman pertama selama halaman Cari terbuka: hasil sumber tercepat tampil dulu, yang menyusul digabung ke daftar yang sama. Berhenti sendiri saat
     * kata kuncinya berganti. Daftar satu jenis tetap lewat [next], karena satu halamannya bisa saja kosong.
     */
    suspend fun open() {
        if (done || items != null && page == 0 || loading) return
        if (listed) { if (items == null) next(); return }
        val had = items.orEmpty().size
        loading = true; failed = false
        try {
            steps().collect { s ->
                if (paging || !s.settled && s.items.size < had) return@collect
                items = joined(emptyList(), s.items); more = s.next; page = 1; loading = !s.settled
            }
            done = true
        } catch (e: CancellationException) { throw e } catch (e: Exception) { failed = items == null } finally { if (!paging) loading = false }
    }

    /** Memuat halaman berikutnya; dipanggil lagi saat gulir mendekati ujung atau lewat "Coba lagi". */
    fun next(): Job? {
        if (loading || page > 0 && !more) return null
        if (page == 0 && !listed) return Boot.scope.launch { open() }
        loading = true; failed = false; paging = page > 0
        return Boot.scope.launch {
            try {
                val old = items.orEmpty(); var merged = old
                // daftar satu jenis: halaman yang tidak menambah judul baru dilewati, dan daftarnya baru habis bila katalognya memang habis
                var tries = if (listed) 4 else 1
                do {
                    val r = SourceRegistry.searchGenres(key.category, key.text, key.type, "", "popular", emptyList(), page + 1)
                    merged = joined(merged, r.items)
                    page++; more = r.next
                } while (r.next && merged.size == old.size && --tries > 0)
                more = more && (listed || merged.size > old.size); items = merged
            } catch (e: CancellationException) { throw e } catch (e: Exception) { failed = true } finally { loading = false }
        }
    }

    private fun joined(old: List<Anime>, add: List<Anime>): List<Anime> {
        val source = SourceRegistry.forCategory(key.category)
        return SearchLogic.mergePages(old, add, { it.title }, { it.id }, { source?.searchRank(it) ?: 0 }).distinctBy { it.id }
    }
}

/** Beberapa pencarian terakhir diingat, supaya kembali dari Info tidak memuat ulang. */
object SearchModel {
    private val memory = object : LinkedHashMap<SearchKey, SearchResult>(16, .75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<SearchKey, SearchResult>?) = size > 20
    }
    fun of(key: SearchKey): SearchResult = memory.getOrPut(key) { SearchResult(key) }
}
