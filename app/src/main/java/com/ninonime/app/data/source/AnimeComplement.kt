package com.ninonime.app.data.source

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Orkestrasi sumber utama (Samehadaku) + pelengkap (Kuronime), generik & murni (dites di jvm-tests).
 *  - Keduanya dipanggil PARALEL; galat/keterlambatan pelengkap TIDAK PERNAH membuat hasil utama gagal atau lama.
 *  - Utama sukses: tunggu pelengkap paling lama [graceMs] sesudah utama selesai (lewat itu dibatalkan), lalu gabung lewat [AnimeMerge].
 *  - Utama gagal/down: pakai hasil pelengkap bila ada (menunggu sampai [fallbackWaitMs]); bila pelengkap juga gagal, galat UTAMA dilempar.
 *  - [useComplement] false (mis. halaman ≥ 2): pelengkap tidak dipanggil sama sekali; utama gagal tetap melempar galatnya.
 */
object AnimeComplement {
    const val GRACE_MS = 2500L
    const val FALLBACK_WAIT_MS = 8000L

    suspend fun <T> combine(
        useComplement: Boolean,
        primary: suspend () -> Pair<List<T>, Boolean>,
        complement: suspend () -> Pair<List<T>, Boolean>,
        title: (T) -> String, type: (T) -> String,
        graceMs: Long = GRACE_MS, fallbackWaitMs: Long = FALLBACK_WAIT_MS,
    ): Pair<List<T>, Boolean> = combineWith(useComplement, primary, complement, graceMs, fallbackWaitMs) { p, c -> AnimeMerge.merge(p, c, title, type) }

    /** Seperti [combine] dengan cara menggabung sendiri ([join]: utama, pelengkap → hasil), mis. stream: pelengkap di DEPAN tanpa dedupe nama. */
    suspend fun <T> combineWith(
        useComplement: Boolean,
        primary: suspend () -> Pair<List<T>, Boolean>,
        complement: suspend () -> Pair<List<T>, Boolean>,
        graceMs: Long = GRACE_MS, fallbackWaitMs: Long = FALLBACK_WAIT_MS,
        join: (List<T>, List<T>) -> List<T>,
    ): Pair<List<T>, Boolean> = coroutineScope {
        val p = async { attempt(primary) }
        val c = if (useComplement) async { attempt(complement) } else null
        val pr = p.await()
        if (pr.isSuccess) {
            val cr = c?.let { d -> withTimeoutOrNull(graceMs) { d.await() }.also { if (it == null) d.cancel() } }?.getOrNull()
            val base = pr.getOrThrow()
            if (cr == null || cr.first.isEmpty()) base else join(base.first, cr.first) to base.second
        } else {
            val cr = c?.let { d -> withTimeoutOrNull(fallbackWaitMs) { d.await() }.also { if (it == null) d.cancel() } }?.getOrNull()
            cr ?: throw pr.exceptionOrNull()!!
        }
    }

    /**
     * Seperti [combine] untuk BANYAK pelengkap sekaligus (mis. Kuronime + NinoNime 4 + NinoNime 3).
     * Urutan pelengkap dipertahankan; hasil yang selesai sebelum batas waktu dipakai (parsial pun boleh).
     */
    suspend fun <T> combineMany(
        useComplements: Boolean,
        primary: suspend () -> Pair<List<T>, Boolean>,
        complements: List<suspend () -> Pair<List<T>, Boolean>>,
        title: (T) -> String, type: (T) -> String,
        graceMs: Long = GRACE_MS, fallbackWaitMs: Long = FALLBACK_WAIT_MS,
    ): Pair<List<T>, Boolean> = combineManyWith(useComplements, primary, complements, graceMs, fallbackWaitMs) { p, cs ->
        cs.fold(p) { acc, c -> AnimeMerge.merge(acc, c, title, type) }
    }

    /** Seperti [combineMany] dengan cara menggabung sendiri ([join]: utama, daftar pelengkap non-kosong → hasil). */
    suspend fun <T> combineManyWith(
        useComplements: Boolean,
        primary: suspend () -> Pair<List<T>, Boolean>,
        complements: List<suspend () -> Pair<List<T>, Boolean>>,
        graceMs: Long = GRACE_MS, fallbackWaitMs: Long = FALLBACK_WAIT_MS,
        join: (List<T>, List<List<T>>) -> List<T>,
    ): Pair<List<T>, Boolean> = coroutineScope {
        val p = async { attempt(primary) }
        val slots = arrayOfNulls<Pair<List<T>, Boolean>>(complements.size)
        val jobs = if (useComplements) complements.mapIndexed { i, fn ->
            async {
                val r = attempt(fn)
                r.getOrNull()?.let { slots[i] = it }
                r
            }
        } else emptyList()
        val pr = p.await()
        suspend fun collect(waitMs: Long): List<Pair<List<T>, Boolean>> {
            if (jobs.isEmpty()) return emptyList()
            withTimeoutOrNull(waitMs) { jobs.forEach { it.await() } }
            jobs.forEach { it.cancel() }
            return slots.filterNotNull()
        }
        if (pr.isSuccess) {
            val base = pr.getOrThrow()
            val extra = collect(graceMs).map { it.first }.filter { it.isNotEmpty() }
            if (extra.isEmpty()) base else join(base.first, extra) to base.second
        } else {
            val got = collect(fallbackWaitMs)
            if (got.isEmpty()) throw pr.exceptionOrNull()!!
            val next = got.firstOrNull { it.first.isNotEmpty() }?.second ?: got.first().second
            join(emptyList(), got.map { it.first }) to next
        }
    }

    private suspend fun <R> attempt(block: suspend () -> R): Result<R> =
        try { Result.success(block()) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
}
