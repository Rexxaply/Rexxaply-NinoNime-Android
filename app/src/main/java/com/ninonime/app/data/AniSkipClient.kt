package com.ninonime.app.data

import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.SourceRanges
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

/**
 * Letak lagu pembuka (OP) dan penutup (ED) dari AniSkip (api.aniskip.com, gratis) untuk tombol "Lewati Intro/Ending" di HP dan PC.
 * Dipanggil di latar setelah videonya berjalan; gagal apa pun = daftar kosong tanpa galat, jadi pemutaran tidak pernah menunggu.
 * Jawabannya (termasuk "tidak ada datanya") diingat di memori per (malId, episode), supaya ganti server atau kualitas tidak bertanya lagi.
 */
object AniSkipClient {
    private const val BASE = "https://api.aniskip.com/v2/skip-times"
    private const val TIMEOUT_MS = 4_000L
    private const val MATCH_MS = 8_000L
    private const val MAX_BODY = 64L * 1024
    private const val CACHE_MAX = 200

    private val cache = ConcurrentHashMap<Pair<Int, Int>, List<SkipSegment>>()

    /** Bagian yang bisa dilewati di episode ini. Hanya Anime (lihat [SkipRules.plan]); [durMs] = panjang video yang sedang diputar. */
    suspend fun load(a: Anime, episode: Int, noText: String, durMs: Long): List<SkipSegment> {
        if (SkipRules.plan(a.category, a.id) != SkipPlan.LOOKUP || durMs <= 0) return emptyList()
        val no = SkipRules.episodeNo(episode, noText, a.type) ?: return emptyList()
        val mal = malId(a)
        return if (mal <= 0) emptyList() else SkipRules.fit(fetch(mal, no, (durMs + 500) / 1000), durMs)
    }

    /**
     * Id MyAnimeList; 0 = tidak diketahui. Judul katalog memakai idnya sendiri. Judul dari sumber lain punya id buatan aplikasi, jadi
     * dicocokkan lewat judulnya ke AniList, yang jawabannya disimpan di perangkat oleh [AnimeExtras.matchOf].
     */
    private suspend fun malId(a: Anime): Int {
        if (a.id in 1 until SourceRanges.KISSKH) return a.id
        return try { withTimeoutOrNull(MATCH_MS) { AnimeExtras.matchOf(a) }?.malId ?: 0 } catch (e: CancellationException) { throw e } catch (_: Exception) { 0 }
    }

    private suspend fun fetch(malId: Int, episode: Int, durationSec: Long): List<SkipSegment> {
        cache[malId to episode]?.let { return it }
        val url = "$BASE/$malId/$episode?types[]=op&types[]=ed&episodeLength=$durationSec"
        val (code, body) = try {
            withTimeoutOrNull(TIMEOUT_MS) {
                val call = SourceHttp.client.newCall(Request.Builder().url(url).header("Accept", "application/json").build())
                SourceHttp.await(call) { r -> r.code to with(SourceHttp) { r.textCapped(MAX_BODY) } }
            }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { null } ?: return emptyList()
        // 404 = AniSkip memang tidak punya episode ini (jawaban sah, ikut diingat); kode lain selain 200 = gagal, boleh dicoba lagi nanti
        val found = (if (code == 200 || code == 404) SkipRules.parse(body) else null) ?: return emptyList()
        if (cache.size >= CACHE_MAX) cache.clear()
        cache[malId to episode] = found
        return found
    }
}
