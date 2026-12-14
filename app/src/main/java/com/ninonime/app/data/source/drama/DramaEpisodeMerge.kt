package com.ninonime.app.data.source.drama

import com.ninonime.app.data.EpCode

/**
 * Representasi ringan satu episode untuk penggabungan (union/merge) lintas sumber Drama (murni, tanpa Android, diuji di jvm-tests).
 * Kunci unik = pasangan `(season, no)` sehingga serial multi-season (mis. S1E4 vs S2E4) tidak pernah bentrok atau saling menimpa.
 */
internal data class EpSlot(
    val season: Int,
    val no: Int,
    val key: String,
    val title: String = "Episode $no",
    val aired: String = "",
    val filler: Boolean = false,
) {
    val code: Int get() = EpCode.code(season, no)
}

internal object DramaEpisodeMerge {
    /** Awalan kunci episode yang hanya tersedia di sumber cadangan VIP (LK21/Nontondrama). */
    const val VIP_EP_PREFIX = "vip_ep|"
    /** Awalan kunci episode yang hanya tersedia di sumber cadangan DK (KissKh). */
    const val DK_EP_PREFIX = "dk_ep|"

    /**
     * Gabungkan (union) daftar episode sumber utama dengan satu atau lebih sumber cadangan berdasarkan kunci unik `(season, no)`:
     * - Jika `(season, no)` sudah ada di utama → pertahankan entri utama (pilihan server cadangan tetap digabung saat diputar).
     * - Jika `(season, no)` hanya ada di cadangan → otomatis tambahkan ke daftar episode tanpa menimpa season lain.
     * - Hasil diurutkan naik menurut `(season, no)`.
     */
    fun union(primary: List<EpSlot>, backups: List<List<EpSlot>>): List<EpSlot> {
        if (backups.all { it.isEmpty() }) return primary.sortedWith(compareBy<EpSlot> { it.season }.thenBy { it.no })
        val useSeasons = primary.any { it.season > 0 } || backups.any { list -> list.any { it.season > 0 } }
        fun normSeason(s: Int): Int = if (useSeasons && s <= 0) 1 else s

        val merged = LinkedHashMap<Pair<Int, Int>, EpSlot>()
        for (ep in primary) {
            if (ep.no <= 0) continue
            val se = normSeason(ep.season)
            val slot = if (se == ep.season) ep else ep.copy(season = se)
            merged.putIfAbsent(se to ep.no, slot)
        }
        for (list in backups) {
            for (ep in list) {
                if (ep.no <= 0) continue
                val se = normSeason(ep.season)
                val k = se to ep.no
                if (k !in merged) {
                    merged[k] = if (se == ep.season) ep else ep.copy(season = se)
                }
            }
        }
        return merged.values.sortedWith(compareBy<EpSlot> { it.season }.thenBy { it.no })
    }
}
