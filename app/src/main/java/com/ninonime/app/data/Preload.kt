package com.ninonime.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Pemanasan data saat aplikasi dibuka (dipanggil layar pembuka): isi store yang dibaca Beranda supaya langsung tampil tanpa kerangka kosong.
 * Tiap bagian berdiri sendiri; yang gagal / lambat dilewati (layar masing-masing tetap memuat sendiri), jadi tidak pernah menahan pengguna.
 */
object Preload {
    suspend fun run(timeoutMs: Long = 6000) {
        // Drama dimuat lepas (tidak menahan layar pembuka): sampai Beranda tampil, raknya biasanya sudah siap
        if (com.ninonime.app.data.source.drama.DramaSource.visible) ShelfLoader.warmDrama()
        withTimeoutOrNull(timeoutMs) {
            coroutineScope {
                val jobs = listOf(
                    async { if (HomeStore.hot == null) runCatching { com.ninonime.app.data.source.SourceRegistry.hot() }.onSuccess { HomeStore.hot = it } },
                    async {
                        if (HomeStore.season.isEmpty()) runCatching { com.ninonime.app.data.source.SourceRegistry.season(1) }.onSuccess { r ->
                            if (HomeStore.season.isEmpty()) {
                                HomeStore.season.addAll(r.items); HomeStore.seasonMore = r.next; HomeStore.seasonPage = 2
                            }
                        }
                    },
                    async { if (HomeStore.donghuaSeason == null) runCatching { com.ninonime.app.data.source.SourceRegistry.donghuaLatest() }.onSuccess { HomeStore.donghuaSeason = it } },
                    async { ShelfLoader.ensure("end") },
                    async { ShelfLoader.ensure("movie") },
                )
                jobs.forEach { runCatching { it.await() } }
            }
        }
    }
}

/**
 * Muat/segarkan satu rak Beranda: satu pemuatan per rak dipakai bersama (Preload, prefetchShelves, dan ShelfSection tidak saling dobel).
 * Sukses → [HomeStore.shelf] diganti + salinan lokal diperbarui; gagal/kosong → isi lama (salinan lokal) dipertahankan.
 */
object ShelfLoader {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inflight = java.util.concurrent.ConcurrentHashMap<String, Deferred<Unit>>()

    suspend fun refresh(kind: String) {
        val mine = scope.async(start = CoroutineStart.LAZY) {
            try {
                runCatching { com.ninonime.app.data.source.SourceRegistry.shelf(kind) }.onSuccess { items ->
                    if (items.isNotEmpty() || HomeStore.shelf[kind] == null) HomeStore.shelf[kind] = items
                    if (items.isNotEmpty()) { HomeStore.stale.remove(kind); ShelfSnapshot.save(HomeStore.appCtx, kind, items) }
                }
            } finally { inflight.remove(kind) }
            Unit
        }
        val d = inflight.putIfAbsent(kind, mine) ?: mine.also { it.start() }
        if (d !== mine) mine.cancel()
        d.await()
    }

    /** Belum ada isi → tunggu pemuatan (layar pembuka); hanya salinan lokal → tampil dulu, segarkan di belakang tanpa menunggu. */
    suspend fun ensure(kind: String) {
        if (HomeStore.shelf[kind] == null) refresh(kind) else if (kind in HomeStore.stale) scope.launch { refresh(kind) }
    }

    /** Pemanasan Drama di belakang layar (rak Beranda + daftar anime IDLIX untuk Top Jepang/Korea). */
    fun warmDrama() {
        if (HomeStore.shelf["drama"] == null || "drama" in HomeStore.stale) scope.launch { refresh("drama") }
        com.ninonime.app.data.source.drama.DramaAnimeSet.warm("JP"); com.ninonime.app.data.source.drama.DramaAnimeSet.warm("KR")
    }
}
