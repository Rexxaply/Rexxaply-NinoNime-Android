package com.ninonime.app.data

import com.ninonime.app.data.komik.KOMIK_SOURCES
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.source.SourceRanges
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** Melengkapi tujuan notifikasi ([NotifLink]) sampai halamannya bisa dibuka; dipakai HP dan PC. */
object NotifOpen {
    private const val WAIT_MS = 7_000L

    /** Judul untuk halaman Info, dengan kategori dan sumber yang benar walau belum pernah dibuka di perangkat ini. null = tidak boleh dibuka. */
    suspend fun title(t: NotifLink.Title): Anime? {
        val cat = NotifLogic.titleCategory(t.id) ?: return null
        val src = SourceRanges.of(t.id)?.sourceId.orEmpty()
        if (AnimeCache.get(t.id) == null) storedAnime(t.id)?.let(AnimeCache::put)
        // tanpa judul (balasan komentar) halamannya tidak bisa dicari di sumbernya, jadi kuncinya ditanyakan ke server
        if (src.isNotEmpty() && AnimeCache.get(t.id)?.sourceKey.isNullOrEmpty()) quiet { Social.learnSource(t.id, t.title) }
        return AnimeCache.get(t.id) ?: Anime(id = t.id, title = t.title, cover = t.cover, category = cat, sourceId = src).also(AnimeCache::put)
    }

    /** Sumber dan id komiknya; null = tidak ditemukan. */
    suspend fun comic(ask: ComicAsk): Pair<String, String>? {
        val sources = KOMIK_SOURCES.filter { it.ready }.mapTo(HashSet()) { it.id }
        fun find(a: ComicAsk) = NotifLogic.comicOf(a, sources, KomikLibrary.lib.toList())
        find(ask)?.let { return it }
        // aplikasi baru saja dibuka: Koleksinya belum termuat
        if (KomikLibrary.lib.isEmpty()) KomikLibrary.loadLocalSnapshot()
        find(ask)?.let { return it }
        quiet { while (KomikLibrary.loading) delay(100); KomikLibrary.refresh() }
        find(ask)?.let { return it }
        if (ask.id.isNotEmpty()) return null
        // push tidak membawa id komiknya: dicocokkan dengan baris yang sama di kotak lonceng
        val same = quiet { Social.notifs() }?.firstOrNull { it.fromNinokuu && it.comicId.isNotEmpty() && it.body == ask.body && NotifLogic.popupTitle(it) in listOf(ask.title, "Ninokuu · ${ask.title}") }
        return same?.let { find(ask.copy(src = it.source, id = it.comicId, link = it.link)) }
    }

    private suspend fun <T> quiet(block: suspend () -> T): T? =
        try { withTimeoutOrNull(WAIT_MS) { block() } } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
}
