package com.ninonime.app.data.source.drama

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Daftar slug anime IDLIX per negara ("JP"/"KR"), dipakai membuang anime dari rak Top Drama Jepang/Korea: kartu `/api/browse` IDLIX tidak
 * memuat genre, jadi satu-satunya cara andal adalah menanyakan `genre=animation&country=XX` lalu mencocokkan slug.
 *
 * Dimuat di latar belakang ([PAGES] halaman paralel), disimpan [TTL_MS] (30 menit); satu pemuatan dipakai bersama. Kegagalan/terlambat = null
 * (pemanggil menampilkan rak tanpa saringan ini dan tidak menyimpannya di cache, lihat [DramaSource.section]).
 */
internal object DramaAnimeSet {
    private const val PAGES = 4
    private const val TTL_MS = 30 * 60_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private class Entry(val slugs: Set<String>, val at: Long)
    private val cache = HashMap<String, Entry>()
    private val jobs = HashMap<String, Deferred<Set<String>?>>()

    private fun fresh(country: String): Set<String>? = synchronized(this) {
        cache[country]?.takeIf { System.currentTimeMillis() - it.at < TTL_MS }?.slugs
    }

    private fun start(country: String): Deferred<Set<String>?> = synchronized(this) {
        jobs[country]?.takeIf { it.isActive }?.let { return it }
        val d = scope.async {
            val out = HashSet<String>()
            val ok = (1..PAGES).map { p -> async { runCatching { DramaFetch.animeSlugs(country, p) }.getOrNull() } }.awaitAll()
            // gagal total = tidak dipakai (bukan "tidak ada anime"); sebagian halaman gagal tetap dipakai
            if (ok.all { it == null }) null else {
                ok.forEach { it?.let(out::addAll) }
                // disimpan oleh pemuatnya sendiri: hasil yang datang setelah pemanggil menyerah tetap terpakai pada panggilan berikutnya
                synchronized(this@DramaAnimeSet) { cache[country] = Entry(out, System.currentTimeMillis()) }
                out
            }
        }
        jobs[country] = d
        d
    }

    /** Set slug untuk [country]; menunggu paling lama [waitMs] bila belum ada di cache. Null = belum/tidak tersedia. */
    suspend fun get(country: String, waitMs: Long): Set<String>? {
        fresh(country)?.let { return it }
        return withTimeoutOrNull(waitMs) { start(country).await() }
    }

    /** Mulai memuat di belakang layar tanpa menunggu (pemanasan). */
    fun warm(country: String) { if (fresh(country) == null) start(country) }

    /** Slug judul dari [Anime.sourceKey] ("series/slug" atau "movie/slug"). */
    fun slugOf(sourceKey: String): String = sourceKey.substringAfter('/')
}
