package com.ninonime.app.data.source

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Daftar satu jenis (TV, BD, Movie, OVA, ONA, Special) tanpa kata kunci, dirangkai dari beberapa katalog. Sumber utama ditampilkan sampai habis
 * (Special-nya hanya belasan judul), lalu diteruskan halaman demi halaman dari [rest]. Murni (dites di jvm-tests); satu objek = satu daftar yang
 * sedang digulir, dan halaman 1 selalu memulainya dari awal.
 *
 * Satu katalog yang gagal tidak menghentikan yang lain. Yang menolak ([blocked], mis. HTTP 403) dilewati sampai daftar dimulai lagi; yang gagal
 * karena jaringan dicoba sekali lagi di halaman berikutnya. Galat hanya dilempar bila tidak ada satu katalog pun yang menjawab.
 */
class TypeCatalog<T>(
    private val primary: suspend (Int) -> Pair<List<T>, Boolean>,
    private val rest: List<suspend (Int) -> Pair<List<T>, Boolean>>,
    private val title: (T) -> String, private val type: (T) -> String,
    private val waitMs: Long = 9_000,
    private val blocked: (Exception) -> Boolean = { false },
) {
    /** Halaman yang memuat halaman pertama [rest]; 0 = sumber utama belum habis. */
    private var from = 0
    /** Halaman terakhir sumber utama. */
    private var ended = 0
    /** Halaman terakhir tiap katalog [rest]; [SKIP] = dilewati. */
    private val last = IntArray(rest.size)
    private val misses = IntArray(rest.size)
    private var failure: Exception? = null

    private fun restart() { last.fill(Int.MAX_VALUE); misses.fill(0) }
    init { restart() }

    suspend fun page(p: Int): Pair<List<T>, Boolean> {
        if (p <= 1) { from = 0; restart() }
        if (from in 1..p && !(from == p && p == ended)) return more(p - from + 1) ?: throw (failure ?: IllegalStateException("Katalog belum bisa dimuat."))
        val main = try { primary(p) } catch (e: CancellationException) { throw e } catch (e: Exception) {
            // sumber utama tidak terjangkau, di awal atau di tengah gulir: katalog lain mengambil alih dari halaman pertamanya
            from = p; ended = 0; restart()
            return more(1) ?: run { from = 0; throw e }
        }
        if (main.second) return main
        ended = p; from = p
        val extra = more(1) ?: run {
            if (last.all { it == SKIP }) return main.first to false      // semuanya menolak: cukup dari sumber utama
            from = p + 1; return main.first to true                      // jaringan: dicoba lagi lewat halaman berikutnya
        }
        return AnimeMerge.merge(main.first, extra.first, title, type) to extra.second
    }

    /** Halaman ke-[n] dari semua katalog lain sekaligus; null bila semuanya gagal. */
    private suspend fun more(n: Int): Pair<List<T>, Boolean>? = coroutineScope {
        val open = rest.indices.filter { n <= last[it] }
        if (open.isEmpty()) return@coroutineScope emptyList<T>() to false
        val got = open.map { i ->
            async {
                try { withTimeoutOrNull(waitMs) { rest[i](n) }?.also { if (!it.second) last[i] = n } } catch (e: CancellationException) { throw e } catch (e: Exception) {
                    failure = e; if (blocked(e)) last[i] = SKIP
                    null
                }
            }
        }.awaitAll()
        val answered = got.any { it != null }
        open.forEachIndexed { k, i ->
            if (got[k] != null) misses[i] = 0
            // dihitung hanya bila katalog lain menjawab, supaya internet yang sedang putus tidak dianggap kesalahan sumbernya
            else if (answered && ++misses[i] >= MAX_MISSES) last[i] = SKIP
        }
        if (!answered) return@coroutineScope if (n > 1 && open.all { last[it] == SKIP }) emptyList<T>() to false else null
        // yang gagal di halaman ini tetap dianggap punya lanjutan, kecuali sudah dilewati
        got.filterNotNull().fold(emptyList<T>()) { acc, r -> AnimeMerge.merge(acc, r.first, title, type) } to
            open.indices.any { k -> got[k]?.second ?: (last[open[k]] != SKIP) }
    }

    private companion object { const val SKIP = 0; const val MAX_MISSES = 2 }
}
