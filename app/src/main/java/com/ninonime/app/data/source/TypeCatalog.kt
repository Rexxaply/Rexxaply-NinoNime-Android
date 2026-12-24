package com.ninonime.app.data.source

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Daftar satu jenis (TV, Movie, OVA, ONA, Special) tanpa kata kunci, dirangkai dari beberapa katalog. Sumber utama ditampilkan sampai habis
 * (Special-nya hanya belasan judul), lalu diteruskan halaman demi halaman dari [rest]. Murni (dites di jvm-tests); satu objek = satu daftar yang
 * sedang digulir, dan halaman 1 selalu memulainya dari awal.
 */
class TypeCatalog<T>(
    private val primary: suspend (Int) -> Pair<List<T>, Boolean>,
    private val rest: List<suspend (Int) -> Pair<List<T>, Boolean>>,
    private val title: (T) -> String, private val type: (T) -> String,
    private val waitMs: Long = 9_000,
) {
    /** Halaman yang memuat halaman pertama [rest]; 0 = sumber utama belum habis. */
    private var from = 0
    private val last = IntArray(rest.size) { Int.MAX_VALUE }

    suspend fun page(p: Int): Pair<List<T>, Boolean> {
        if (p <= 1) { from = 0; last.fill(Int.MAX_VALUE) }
        if (from in 1..p && !(from == p && p == ended)) return more(p - from + 1) ?: throw (failure ?: IllegalStateException("Katalog belum bisa dimuat."))
        val main = try { primary(p) } catch (e: CancellationException) { throw e } catch (e: Exception) {
            // sumber utama tidak terjangkau sejak awal: katalog lain mengambil alih
            if (p > 1) throw e
            from = 1; ended = 0
            return more(1) ?: throw e
        }
        if (main.second) return main
        ended = p; from = p
        val extra = more(1) ?: run { from = p + 1; return main.first to true }      // katalog lain gagal: dicoba lagi lewat halaman berikutnya
        return AnimeMerge.merge(main.first, extra.first, title, type) to extra.second
    }
    /** Halaman terakhir sumber utama. */
    private var ended = 0
    private var failure: Exception? = null

    /** Halaman ke-[n] dari semua katalog lain sekaligus; null bila semuanya gagal. */
    private suspend fun more(n: Int): Pair<List<T>, Boolean>? = coroutineScope {
        val open = rest.indices.filter { n <= last[it] }
        if (open.isEmpty()) return@coroutineScope emptyList<T>() to false
        val got = open.map { i ->
            async {
                try { withTimeoutOrNull(waitMs) { rest[i](n) }?.also { if (!it.second) last[i] = n } } catch (e: CancellationException) { throw e } catch (e: Exception) { failure = e; null }
            }
        }.awaitAll()
        if (got.all { it == null }) return@coroutineScope null
        // yang gagal di halaman ini tetap dianggap punya lanjutan
        got.filterNotNull().fold(emptyList<T>()) { acc, r -> AnimeMerge.merge(acc, r.first, title, type) } to got.any { it == null || it.second }
    }
}
