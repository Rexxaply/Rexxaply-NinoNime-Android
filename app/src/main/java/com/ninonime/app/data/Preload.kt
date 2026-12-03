package com.ninonime.app.data

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Pemanasan data saat aplikasi dibuka (dipanggil layar pembuka): isi store yang dibaca Beranda supaya langsung tampil tanpa kerangka kosong.
 * Tiap bagian berdiri sendiri; yang gagal / lambat dilewati (layar masing-masing tetap memuat sendiri), jadi tidak pernah menahan pengguna.
 */
object Preload {
    suspend fun run(timeoutMs: Long = 6000) {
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
                    async { if (HomeStore.shelf["end"] == null) runCatching { com.ninonime.app.data.source.SourceRegistry.shelf("end") }.onSuccess { HomeStore.shelf["end"] = it } },
                    async { if (HomeStore.shelf["movie"] == null) runCatching { com.ninonime.app.data.source.SourceRegistry.shelf("movie") }.onSuccess { HomeStore.shelf["movie"] = it } },
                )
                jobs.forEach { runCatching { it.await() } }
            }
        }
    }
}
