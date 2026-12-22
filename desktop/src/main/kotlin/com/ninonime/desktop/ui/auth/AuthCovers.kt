package com.ninonime.desktop.ui.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Anime
import com.ninonime.app.data.HomeStore
import com.ninonime.app.data.source.SourceRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/** Sampul untuk latar layar masuk: yang tersimpan dari Beranda dulu, lalu katalog publik. Kosong → latar warna saja. */
object AuthCovers {
    var urls by mutableStateOf<List<String>>(emptyList()); private set
    private val adult = setOf("ecchi", "hentai", "erotica")

    suspend fun load() {
        if (urls.size >= ENOUGH) return
        val saved = HomeStore.hot.orEmpty() + HomeStore.shelf.values.flatten()
        if (pick(saved).size >= 12) urls = pick(saved)
        if (urls.size >= ENOUGH) return
        val got = withTimeoutOrNull(20_000) {
            coroutineScope {
                listOf<suspend () -> List<Anime>>({ SourceRegistry.season(1).items }, { SourceRegistry.hot() }, { SourceRegistry.shelf("end") }, { SourceRegistry.shelf("movie") })
                    .map { async { try { it() } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() } } }.awaitAll().flatten()
            }
        }.orEmpty()
        val all = pick(saved + got)
        if (all.size > urls.size) urls = all
    }

    internal fun pick(items: List<Anime>) = items.filter { a -> a.cover.startsWith("http") && a.genres.none { it.lowercase() in adult } }.map { it.cover }.distinct().take(40)

    private const val ENOUGH = 24
}
