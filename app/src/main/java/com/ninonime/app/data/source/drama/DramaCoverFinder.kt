package com.ninonime.app.data.source.drama

import com.ninonime.app.data.source.GenreLogic
import kotlinx.coroutines.withTimeoutOrNull

/** Judul yang sampulnya dicari. [movie] null = jenisnya tidak diketahui (mis. dari Riwayat). */
internal data class CoverWant(val title: String, val alt: String = "", val year: Int? = null, val movie: Boolean? = null) {
    val key: String get() = MovieBoxMatch.norm(title).let { if (it.isEmpty()) "" else "$it|${year ?: 0}|${movie ?: ""}" }
}

/** Satu hasil cari di sumber lain. */
internal data class CoverHit(val title: String, val alt: String, val year: Int?, val movie: Boolean, val cover: String)

/**
 * Pencari sampul pengganti lintas sumber (murni, diuji di jvm-tests). Sumber ditanya satu per satu menurut urutan [lookups] dan berhenti di
 * yang pertama cocok. Jawaban tiap sumber diingat, termasuk "tidak ada", jadi judul yang sama tidak memicu permintaan berulang; sumber yang
 * galat diistirahatkan [REST_MS] supaya HP yang sedang offline tidak menembaknya untuk setiap kartu.
 */
internal class DramaCoverFinder(
    private val lookups: List<Pair<DramaProvider, suspend (CoverWant) -> List<CoverHit>>>,
    private val timeoutMs: Long = 6_000L,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val answers = GenreLogic.TtlLru<String, List<String>>(MAX, KEEP_MS, now)
    /** "Tidak ada" yang didapat selagi sumber lain galat: mungkin jaringannya yang bermasalah, jadi diingat lebih singkat. */
    private val doubts = GenreLogic.TtlLru<String, List<String>>(MAX, DOUBT_MS, now)
    private val dead = GenreLogic.TtlLru<String, Unit>(MAX, KEEP_MS, now)
    private val rest = java.util.concurrent.ConcurrentHashMap<DramaProvider, Long>()

    /** Alamat [url] terbukti gagal dimuat: tidak ditawarkan lagi. */
    fun markDead(url: String) { if (url.isNotBlank()) dead.put(url, Unit) }

    /** Sampul untuk [want] selain dari sumber [skip] (asal judulnya); null bila tidak ada yang cocok. */
    suspend fun find(want: CoverWant, skip: DramaProvider? = null): String? {
        val key = want.key
        if (key.isEmpty()) return null
        val empty = ArrayList<String>()
        var failed = false
        var found: String? = null
        for ((provider, ask) in lookups) {
            if (provider == skip) continue
            // VIP film dan VIP Series adalah dua situs: cukup yang sejenis
            if (want.movie == true && provider == DramaProvider.VIP_SERIES || want.movie == false && provider == DramaProvider.VIP) continue
            val slot = "$provider|$key"
            var covers = answers.get(slot) ?: doubts.get(slot)
            if (covers == null) {
                if (now() < (rest[provider] ?: 0L)) continue
                val hits = withTimeoutOrNull(timeoutMs) { DramaPriority.quiet { ask(want) } }
                if (hits == null) { failed = true; rest[provider] = now() + REST_MS; continue }
                covers = matching(want, hits)
                if (covers.isEmpty()) empty += slot else answers.put(slot, covers)
            }
            found = covers.firstOrNull { dead.get(it) == null }
            if (found != null) break
        }
        empty.forEach { (if (failed) doubts else answers).put(it, emptyList()) }
        return found
    }

    companion object {
        private const val MAX = 600
        const val KEEP_MS = 30 * 60_000L
        const val DOUBT_MS = 5 * 60_000L
        const val REST_MS = 60_000L

        /** Alamat sampul dari [hits] yang judulnya cocok dengan [want], paling yakin dulu. */
        fun matching(want: CoverWant, hits: List<CoverHit>): List<String> =
            hits.mapNotNull { h -> score(want, h).takeIf { it > 0 }?.let { it to h.cover } }.sortedByDescending { it.first }.map { it.second }.distinct()

        /**
         * 0 = bukan judul yang sama. Tahun berselisih lebih dari satu selalu ditolak (remake). Judul yang persis sama diterima bila jenisnya
         * atau tahunnya cocok; judul yang hanya mirip baru diterima bila tahun DAN jenisnya sama.
         */
        fun score(want: CoverWant, h: CoverHit): Int {
            if (!h.cover.startsWith("http", true)) return 0
            val y = want.year?.takeIf { it > 0 }; val hy = h.year?.takeIf { it > 0 }
            if (y != null && hy != null && kotlin.math.abs(y - hy) > 1) return 0
            val sameYear = y != null && y == hy
            val sameType = want.movie == null || want.movie == h.movie
            val mine = names(want.title, want.alt)
            val exact = names(h.title, h.alt).any { it in mine }
            val base = when {
                exact && (sameType || sameYear) -> 100
                sameYear && sameType && MovieBoxMatch.sameTitle(want.title, h.title) -> 60
                else -> return 0
            }
            return base + (if (sameYear) 20 else 0) + (if (sameType) 10 else 0) - (if (MovieBoxMatch.langTag(h.title) != null) 5 else 0)
        }

        private fun names(vararg t: String): Set<String> = t.map(MovieBoxMatch::norm).filter { it.isNotEmpty() }.toSet()
    }
}
