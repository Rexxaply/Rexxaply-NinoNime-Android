package com.ninonime.desktop.ui.favorites

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.AnimeCache
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.Library
import com.ninonime.app.data.LibraryDisk
import com.ninonime.app.data.episodeSummary
import com.ninonime.app.data.source.MetadataCache
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.data.withStoredSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Pilihan di halaman Favorit, diingat selama aplikasi terbuka. */
internal object FavoritesView {
    var tab by mutableIntStateOf(0)
    var filter by mutableStateOf(SavedFilter.ALL)
    var sort by mutableStateOf(SavedSort.NEW)
    var findSaved by mutableStateOf("")
    var findHistory by mutableStateOf("")
    var findDownloads by mutableStateOf("")
}

/** Koleksi yang sama dengan HP ([Library]): salinan di komputer tampil dulu, lalu disegarkan dari server. */
object FavoritesModel {
    /** Naik tiap data lengkap satu judul datang, supaya nomor episode dan pembagiannya ikut berubah. */
    private var filled by mutableIntStateOf(0)

    val rows: List<SavedRow>? get() {
        filled; MetadataCache.version
        return Library.shown?.filter { it.category != ContentCategory.MATURE }?.distinctBy { it.id }?.map { s ->
            val full = MetadataCache.get(s.id)?.takeIf { it.status.isNotEmpty() } ?: AnimeCache.get(s.id)?.takeIf { it.status.isNotEmpty() }
            SavedRow(s, if (full != null) withStoredSource(full, s.anime) else s.anime, full?.let { episodeSummary(it) }, Library.airOf(s))
        }
    }

    suspend fun load() { LibraryDisk.restore(); Library.load() }

    /** Melengkapi status dan episode satu per satu, pelan supaya tidak kena batas sumbernya. Yang sedang tayang disegarkan sekali tiap aplikasi dibuka. */
    suspend fun fill() {
        for (s in Library.shown.orEmpty()) {
            val c = AnimeCache.get(s.id)
            if (s.category == ContentCategory.MATURE || c != null && c.status.isNotEmpty() && (!c.airing || !LibraryDisk.fresh.add(s.id))) continue
            try {
                val a = SourceRegistry.info(s.id, s.category, s.sourceId, s.sourceKey)
                AnimeCache.put(a.copy(category = s.category, sourceId = s.sourceId.ifEmpty { a.sourceId })); filled++
            } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            delay(380)
        }
        LibraryDisk.save()
    }
}
