package com.ninonime.app.data

import com.ninonime.app.data.source.SourceRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/** Mencari satu judul di sumber NinoNime hanya dari namanya (judul dari NinoBot, hasil cari gambar). */
object TitleFind {
    private val KINDS = listOf(ContentCategory.ANIME, ContentCategory.DONGHUA, ContentCategory.DRAMA)
    private val known = object : LinkedHashMap<String, Anime>(16, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Anime>) = size > 60 }

    /** Judul dari NinoBot; null = tidak ada yang sama. Nama yang berbeda dari sumbernya (misalnya judul Inggris) ditanyakan ke AniList dulu. */
    suspend fun of(title: String): Anime? {
        val key = title.lowercase(); synchronized(known) { known[key] }?.let { return it }
        val names = BotTitles.names(title); if (names.isEmpty()) return null
        val a = withTimeoutOrNull(25_000) { find(names, KINDS) ?: other(names)?.let { find(it, KINDS.take(2)) } }
        if (a != null) synchronized(known) { known[key] = a }
        return a
    }

    /** Semua jenis dicari bersamaan; yang dipakai menurut urutan [kinds]. */
    suspend fun find(names: List<String>, kinds: List<ContentCategory>): Anime? = coroutineScope {
        val words = names.take(3).flatMap { AnimeExtrasLogic.queryVariants(it) }.distinct().take(4)
        val jobs = kinds.map { c -> async { words.firstNotNullOfOrNull { look(c, it, names) } } }
        jobs.firstNotNullOfOrNull { it.await() }.also { for (j in jobs) j.cancel() }
    }

    private suspend fun look(c: ContentCategory, word: String, names: List<String>): Anime? {
        val l = try { withTimeoutOrNull(9_000) { SourceRegistry.searchIn(c, word, "", 1).items } } catch (e: CancellationException) { throw e } catch (e: Exception) { null } ?: return null
        return AnimeExtrasLogic.bestTitleMatch(names, l.map { listOf(it.title, it.alt) })?.let { l[it] }
    }

    /** Nama lain dari AniList; null = tidak dikenal atau tidak terjawab. */
    private suspend fun other(names: List<String>): List<String>? = try {
        val t = names.first(); val m = AnimeExtras.matchOf(Anime(id = -1 - (t.lowercase().hashCode() and 0x3FFFFFFF), title = t))
        if (m == null) null else (listOf(m.title) + AnimeExtras.about(m.anilistId)?.titles.orEmpty()).filter { n -> n.any { it in 'a'..'z' || it in 'A'..'Z' } }.distinctBy { it.lowercase() }.takeIf { it.isNotEmpty() }
    } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
}
