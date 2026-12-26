package com.ninonime.app.data.download

/** Logika murni sinkronisasi daftar episode Info Anime dengan episode yang sudah tersimpan offline (Batch Offline). */
object OfflineEpisodes {
    /** Jumlah episode total: online atau episode offline tertinggi, mana yang lebih besar. */
    fun total(onlineCount: Int, offline: List<Int>): Int {
        val online = onlineCount.coerceAtLeast(0)
        val maxOff = offline.filter { it > 0 }.maxOrNull() ?: 0
        return maxOf(online, maxOff)
    }

    /**
     * Daftar nomor episode yang tampil di Info Anime: 1..total digabung dengan nomor offline, tanpa duplikat.
     * Contoh: 25 episode online + batch offline 1..26 → 26 nomor (1..26), tiap nomor muncul sekali.
     */
    fun merge(onlineCount: Int, offline: List<Int>): List<Int> {
        val total = total(onlineCount, offline)
        if (total <= 0) return emptyList()
        val out = sortedSetOf<Int>()
        for (n in 1..total) out += n
        offline.filter { it > 0 }.forEach { out += it }
        return out.toList()
    }
}
