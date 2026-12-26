package com.ninonime.app.data.source

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Pencarian ke banyak sumber sekaligus yang hasilnya tampil bertahap. Berkas MURNI (dites di jvm-tests).
 *  - Semua sumber dipanggil bersamaan. Begitu satu menjawab, gabungannya langsung dikirim; tiap jawaban berikutnya menghasilkan gabungan baru.
 *  - Urutan [run] `sources` = urutan prioritas: judul kembar tetap memakai kartu dari sumber yang lebih depan, walau sumber itu menjawab belakangan.
 *  - Sesudah [WAIT_MS] pencarian dianggap beres ([Step.settled], tanda memuat hilang) bila sudah ada yang bisa ditampilkan. Sumber yang masih
 *    berjalan tidak ditunggu lagi, tetapi jawabannya tetap ikut digabung bila datang sebelum [MAX_MS].
 *  - Selama belum ada hasil, "tidak ditemukan" baru dinyatakan setelah [EMPTY_MS] dan sedikitnya separuh sumber sudah menjawab.
 *  - Galat hanya dilempar bila tidak ada satu sumber pun yang menjawab (galat sumber pertama didahulukan).
 */
object ProgressiveSearch {
    const val WAIT_MS = 3_000L
    const val EMPTY_MS = 6_000L
    const val MAX_MS = 12_000L

    /** Hasil sampai saat ini. [settled] = tidak perlu tanda memuat lagi; [complete] = semua sumber berhasil menjawab (layak disimpan). */
    class Step<T>(val items: List<T>, val next: Boolean, val settled: Boolean, val complete: Boolean)

    fun <T> run(
        sources: List<suspend () -> Pair<List<T>, Boolean>>,
        waitMs: Long = WAIT_MS, emptyMs: Long = EMPTY_MS, maxMs: Long = MAX_MS,
        join: (List<List<T>>) -> List<T>,
    ): Flow<Step<T>> = flow {
        coroutineScope {
            val got = arrayOfNulls<Result<Pair<List<T>, Boolean>>>(sources.size)
            val ping = Channel<Unit>(Channel.CONFLATED)
            val jobs = sources.mapIndexed { i, fetch ->
                launch {
                    val r = try { Result.success(fetch()) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
                    synchronized(got) { got[i] = r }
                    ping.trySend(Unit)
                }
            }
            val start = System.nanoTime()
            var seen = -1; var items = emptyList<T>(); var shown = false; var wasSettled = false
            while (true) {
                val ms = (System.nanoTime() - start) / 1_000_000
                val now = synchronized(got) { got.toList() }
                val done = now.count { it != null }
                val ok = now.mapNotNull { it?.getOrNull() }
                val over = done == sources.size || ms >= maxMs
                if (over && ok.isEmpty()) throw now.firstNotNullOfOrNull { it?.exceptionOrNull() } ?: IOException("Sumber belum menjawab.")
                val fresh = done != seen
                if (fresh) { seen = done; items = join(ok.map { it.first }) }
                val settled = over || ms >= waitMs && items.isNotEmpty() || ms >= emptyMs && ok.size * 2 >= sources.size
                if ((items.isNotEmpty() || settled) && (!shown || fresh || settled != wasSettled || over)) {
                    val main = now.firstOrNull()?.getOrNull()
                    val next = (main?.second ?: ok.any { it.first.isNotEmpty() && it.second }) && items.isNotEmpty()
                    emit(Step(items, next, settled, ok.size == sources.size))
                    shown = true; wasSettled = settled
                }
                if (over) break
                withTimeoutOrNull(listOf(waitMs, emptyMs, maxMs).first { it > ms } - ms) { ping.receive() }
            }
            jobs.forEach { it.cancel() }
        }
    }

    /** Hasil pencarian yang sama diingat sebentar di memori; yang paling lama tidak dipakai dibuang lebih dulu. */
    class Memory<V : Any>(private val max: Int = 40, private val keepMs: Long = 10 * 60_000L, private val clock: () -> Long = System::currentTimeMillis) {
        private val map = object : LinkedHashMap<String, Pair<Long, V>>(16, .75f, true) {
            override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Pair<Long, V>>?) = size > max
        }
        @Synchronized fun get(key: String): V? = map[key]?.let { (at, v) -> if (clock() - at < keepMs) v else { map.remove(key); null } }
        @Synchronized fun put(key: String, v: V) { map[key] = clock() to v }
    }
}
