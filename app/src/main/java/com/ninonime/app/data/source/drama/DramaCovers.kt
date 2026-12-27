package com.ninonime.app.data.source.drama

import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.source.SourceRanges
import com.ninonime.app.data.source.tap2play.Tap2PlaySource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap

/**
 * Sampul Drama & Film yang kosong atau gagal dimuat dipinjam dari sumber lain ([DramaPriority.COVERS]). Polanya sama dengan poster
 * Samehadaku (`posterUpdates`): dicari di latar belakang, lalu kartu yang sedang tampil berganti sendiri lewat [swaps]. Hanya judul yang
 * benar-benar terlihat yang memicu pencarian. Aturan dan ingatannya di [DramaCoverFinder].
 */
object DramaCovers {
    private class Slot(val id: String, val want: CoverWant, val from: DramaProvider?)

    private const val MAX = 1_000
    private val finder = DramaCoverFinder(DramaPriority.COVERS.map { p ->
        val fn: suspend (CoverWant) -> List<CoverHit> = { ask(p, it) }
        p to fn
    })
    /** Alamat sampul yang sedang dipakai → judul pemiliknya. Alamat yang tidak terdaftar (Anime, komik) diabaikan [failed]. */
    private val owners = object : LinkedHashMap<String, Slot>(64, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Slot>) = size > MAX
    }
    private val busy = ConcurrentHashMap.newKeySet<String>()
    private val gate = Semaphore(2)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _swaps = MutableStateFlow<Map<String, String>>(emptyMap())
    /** Tempat sampul ([slotOf]) → alamat penggantinya. */
    val swaps: StateFlow<Map<String, String>> = _swaps

    /** Catat [a] dan kembalikan kunci tempat sampulnya di [swaps]: alamat aslinya, atau penanda judul bila sampulnya kosong. */
    fun slotOf(a: Anime): String {
        val want = CoverWant(a.title, a.alt, a.year, when (a.type) { "" -> null; "Movie" -> true; else -> false })
        val id = a.cover.ifBlank { "kosong|${want.key}" }
        return synchronized(owners) { owners.getOrPut(id) { Slot(id, want, providerOf(a)) } }.id
    }

    /** Isi daftar dengan pengganti yang sudah diketahui, tanpa permintaan baru. */
    fun dress(items: List<Anime>): List<Anime> {
        val known = _swaps.value
        if (known.isEmpty()) return items
        return items.map { a -> if (a.category != ContentCategory.DRAMA) a else known[slotOf(a)]?.let { a.copy(cover = it) } ?: a }
    }

    /** Sampul [a] kosong dan kartunya sedang tampil: carikan. */
    fun fill(a: Anime) {
        if (a.category == ContentCategory.DRAMA && a.cover.isBlank()) search(slotOf(a))
    }

    /** Gambar [url] gagal dimuat: carikan pengganti bila ia sampul Drama & Film. Pengganti yang ikut gagal dilanjutkan ke sumber berikutnya. */
    fun failed(url: String) {
        if (synchronized(owners) { owners[url] } == null) return
        finder.markDead(url)
        search(url)
    }

    private fun search(url: String) {
        if (!DramaConfig.live) return
        val slot = synchronized(owners) { owners[url] } ?: return
        if (!busy.add(slot.id)) return
        scope.launch {
            try {
                val cover = gate.withPermit { finder.find(slot.want, slot.from) } ?: return@launch
                synchronized(owners) { owners[cover] = slot }
                publish(slot.id, cover)
            } finally { busy.remove(slot.id) }
        }
    }

    @Synchronized
    private fun publish(id: String, cover: String) {
        val next = LinkedHashMap(_swaps.value)
        next.remove(id); next[id] = cover
        while (next.size > MAX) next.remove(next.keys.first())
        _swaps.value = next
    }

    private fun providerOf(a: Anime): DramaProvider? = when (a.sourceId) {
        Tap2PlaySource.sourceId -> DramaProvider.TAP2PLAY
        KissKhSource.sourceId -> DramaProvider.KISSKH
        VipDramaSource.sourceId -> if (a.type == "Movie") DramaProvider.VIP else DramaProvider.VIP_SERIES
        DramaSource.sourceId -> if (a.sourceKey.startsWith(MovieBoxFetch.KEY_PREFIX)) DramaProvider.MOVIEBOX else DramaProvider.IDLIX
        else -> null
    }

    private suspend fun ask(p: DramaProvider, w: CoverWant): List<CoverHit> {
        // tanpa tanda kurung/tahun: sumber lain jarang menuliskannya dengan cara yang sama
        val q = SourceRanges.searchQueries(w.title).let { l -> l.firstOrNull { '(' !in it && '[' !in it } ?: l.firstOrNull() } ?: return emptyList()
        val items = when (p) {
            DramaProvider.TAP2PLAY -> Tap2PlaySource.search(q, 1)
            DramaProvider.MOVIEBOX -> MovieBoxFetch.searchPage(q, 1).items
            DramaProvider.IDLIX -> DramaFetch.searchIdlix(q, 1).items
            DramaProvider.KISSKH -> KissKhSource.search(q, 1)
            DramaProvider.VIP -> VipDramaSource.searchPage(q, "Movie", 1).items
            DramaProvider.VIP_SERIES -> VipDramaSource.searchPage(q, "Series", 1).items
            DramaProvider.BLURAY -> emptyList()
        }
        return items.map { CoverHit(it.title, it.alt, it.year, it.type == "Movie", it.cover) }
    }
}
