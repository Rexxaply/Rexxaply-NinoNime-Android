package com.ninonime.desktop.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Anime
import com.ninonime.app.data.HomeStore
import com.ninonime.app.data.ShelfLoader
import com.ninonime.app.data.source.MetadataCache
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.data.source.drama.DramaSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Isi Beranda. null = masih dimuat, kosong = tidak ada / gagal (seksinya tidak ditampilkan). */
data class HomeData(val hero: List<Anime>? = null, val hot: List<Anime>? = null, val latest: List<Anime>? = null, val shelves: Map<Shelf, List<Anime>> = emptyMap()) {
    val empty get() = hero?.isEmpty() == true && hot?.isEmpty() == true && latest?.isEmpty() == true && Shelf.entries.all { shelves[it]?.isEmpty() == true }
}

/** Rak Beranda; [kind] = nama rak di SourceRegistry. */
enum class Shelf(val kind: String, val title: String) {
    ANIME("anime", "Anime Terbaru"), DONGHUA("donghua", "Donghua"), DRAMA("drama", "Drama & Film"), END("end", "Baru Tamat"), MOVIE("movie", "Movie"),
}

/** Memuat Beranda sekali per aplikasi dibuka; memakai penyimpanan yang sama dengan HP ([HomeStore]) supaya rak tersimpan langsung tampil. */
object HomeModel {
    private var hero by mutableStateOf(HomeStore.banner)
    private var hot by mutableStateOf(HomeStore.hot)
    private var latest by mutableStateOf<List<Anime>?>(null)
    private val shelves = mutableStateMapOf<Shelf, List<Anime>>().apply { Shelf.entries.forEach { s -> HomeStore.shelf[s.kind]?.let { put(s, it) } } }
    private var loaded = false

    val data: HomeData get() = HomeData(hero, hot, latest, shelves.toMap())

    suspend fun load(force: Boolean = false) {
        if (loaded && !force) return
        loaded = true
        if (force) { if (hero.isNullOrEmpty()) hero = null; if (hot.isNullOrEmpty()) hot = null; if (latest.isNullOrEmpty()) latest = null; shelves.filterValues { it.isEmpty() }.keys.forEach { shelves.remove(it) } }
        coroutineScope {
            Shelf.entries.map { s ->
                async {
                    if (s == Shelf.DRAMA && !DramaSource.visible) { shelves[s] = emptyList(); return@async }
                    quiet { ShelfLoader.refresh(s.kind) }
                    shelves[s] = HomeStore.shelf[s.kind].orEmpty()
                }
            }
            val hotJob = async { quiet { SourceRegistry.hot() }.orEmpty().also { HomeStore.hot = it.ifEmpty { null }; hot = it } }
            val season = async { quiet { SourceRegistry.season(1).items }.orEmpty() }
            val donghua = async { quiet { SourceRegistry.donghuaLatest() }.orEmpty() }
            val (a, d) = awaitAll(season, donghua)
            latest = weave(a.take(20), d.take(10)).distinctBy { it.id }
            hero = pickHero(a, hotJob.await()).also { HomeStore.banner = it.ifEmpty { null } }
        }
        // sinopsis dan skor yang tidak ikut di daftar dilengkapi di belakang layar
        MetadataCache.enrichInBackground((hero.orEmpty() + shelves[Shelf.ANIME].orEmpty()).distinctBy { it.id })
    }

    /** Rekomendasi banner: yang sedang tayang dan belum masuk Top 10 lebih dulu (aturan yang sama dengan HP). */
    internal fun pickHero(season: List<Anime>, hot: List<Anime>): List<Anime> {
        fun norm(t: String) = t.lowercase().filter { it.isLetterOrDigit() }
        val top = hot.mapTo(HashSet()) { norm(it.title) }
        val (dup, fresh) = season.filter { it.cover.isNotBlank() }.distinctBy { it.id }.partition { norm(it.title) in top }
        return (fresh + dup).ifEmpty { hot }.take(6)
    }

    /** Dua anime, satu donghua, berselang-seling. */
    internal fun weave(a: List<Anime>, d: List<Anime>): List<Anime> = buildList {
        val x = a.iterator(); val y = d.iterator()
        while (x.hasNext() || y.hasNext()) { repeat(2) { if (x.hasNext()) add(x.next()) }; if (y.hasNext()) add(y.next()) }
    }

    private suspend fun <T> quiet(block: suspend () -> T): T? = try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
}
