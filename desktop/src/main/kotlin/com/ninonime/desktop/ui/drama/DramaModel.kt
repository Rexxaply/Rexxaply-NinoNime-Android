package com.ninonime.desktop.ui.drama

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Anime
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.data.source.drama.DramaShelf
import com.ninonime.app.data.source.drama.DramaSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** Rak halaman Drama & Film; tidak ada kuncinya = masih dimuat, daftar kosong = gagal atau memang kosong. */
data class DramaData(val shelves: Map<DramaShelf, List<Anime>>, val genres: List<String>) {
    val empty get() = DramaShelf.entries.all { shelves[it]?.isEmpty() == true }
}

object DramaModel {
    private val shelves = mutableStateMapOf<DramaShelf, List<Anime>>()
    private var genres by mutableStateOf<List<String>>(emptyList())
    val data get() = DramaData(shelves.toMap(), genres)

    /** Rak yang belum ada atau kosong dicoba lagi tiap halaman dibuka; [force] membuang semuanya. */
    suspend fun load(force: Boolean = false) = coroutineScope {
        if (force) DramaSource.invalidateCache()
        DramaShelf.entries.filter { force || shelves[it].isNullOrEmpty() }.forEach { s ->
            shelves.remove(s)
            async { shelves[s] = quiet { SourceRegistry.dramaShelf(s).items }.orEmpty() }
        }
        if (genres.isEmpty()) async { genres = quiet { SourceRegistry.dramaGenres().map { it.name } }.orEmpty() }
    }

    private suspend fun <T> quiet(block: suspend () -> T): T? = try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
}
