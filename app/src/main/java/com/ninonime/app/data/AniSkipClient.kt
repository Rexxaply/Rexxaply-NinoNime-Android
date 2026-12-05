package com.ninonime.app.data

import com.ninonime.app.data.source.SourceHttp
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

/**
 * Penanda Intro (OP) dan Ending (ED) dari AniSkip (api.aniskip.com, gratis). Dipakai pemutar untuk tombol "Lewati Intro/Ending".
 * Gagal apa pun (jaringan, timeout 4 detik, format aneh) → null tanpa melempar: pemutaran tidak terpengaruh dan pemutar memakai fallback manual.
 * Hasil (termasuk "AniSkip tidak punya datanya") disimpan di memori per (malId, episode) agar ganti server/kualitas tidak memanggil ulang.
 */
object AniSkipClient {
    private const val BASE = "https://api.aniskip.com/v2/skip-times"
    private const val TIMEOUT_MS = 4_000L
    private const val MAX_BODY = 64L * 1024
    private const val CACHE_MAX = 200

    private val cache = ConcurrentHashMap<Pair<Int, Int>, SkipTimes>()

    fun cached(malId: Int, episode: Int): SkipTimes? = cache[malId to episode]

    /** [durationSec] = panjang video (detik) yang dikirim sebagai `episodeLength`. Null = gagal / dibatalkan (tidak disimpan, boleh dicoba lagi nanti). */
    suspend fun fetch(malId: Int, episode: Int, durationSec: Long): SkipTimes? {
        if (malId <= 0 || episode <= 0) return null
        cached(malId, episode)?.let { return it }
        val url = "$BASE/$malId/$episode?types=op&types=ed&episodeLength=${durationSec.coerceAtLeast(0)}"
        val got = runCatching {
            withTimeoutOrNull(TIMEOUT_MS) {
                val call = SourceHttp.client.newCall(Request.Builder().url(url).header("Accept", "application/json").build())
                SourceHttp.await(call) { r -> r.code to with(SourceHttp) { r.textCapped(MAX_BODY) } }
            }
        }.getOrNull() ?: return null
        val (code, body) = got
        // 404 = AniSkip memang tidak punya data episode ini (itu jawaban sah, ikut di-cache); kode lain selain 200 = gagal
        val t = when (code) {
            200, 404 -> SkipRules.parse(body)
            else -> null
        } ?: return null
        if (cache.size >= CACHE_MAX) cache.clear()
        cache[malId to episode] = t
        return t
    }
}
