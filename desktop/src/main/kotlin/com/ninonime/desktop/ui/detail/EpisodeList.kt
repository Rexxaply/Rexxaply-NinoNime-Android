package com.ninonime.desktop.ui.detail

import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.SeasonGroup
import com.ninonime.app.data.SeasonLogic
import com.ninonime.app.data.airedCount
import com.ninonime.app.data.source.EpisodeMerge

/** Daftar episode siap tampil. Drama memakai kode season (S2E5 = 2005); anime dan donghua memakai nomor biasa. Murni logika, tanpa tampilan. */
class EpisodeList(private val a: Anime, eps: List<EpInfo>) {
    private val drama = a.category == ContentCategory.DRAMA
    val info: Map<Int, EpInfo> = eps.associateBy { it.n }
    val all: List<Int> = if (drama) info.keys.sorted() else (1..airedCount(a, eps.size)).toList()
    val groups: List<SeasonGroup> = if (drama) SeasonLogic.group(all) else emptyList()
    val seasons: Boolean get() = !SeasonLogic.isFlat(groups)
    /** Film: satu putaran tanpa daftar episode. */
    val single = drama && SeasonLogic.isSingle(a.type, all.size)

    fun inSeason(season: Int): List<Int> = if (seasons) groups.firstOrNull { it.season == season }?.nums.orEmpty() else all
    fun firstSeason(last: Int?) = SeasonLogic.initialSeason(groups, last)

    /** Tulisan episode [n]; OVA, Special, dan episode desimal memakai tulisan dari sumbernya ("Episode 12.5"). */
    fun label(n: Int): String = named(n, EpCode.label(a.category, n))
    fun cell(n: Int): String = named(n, EpCode.cell(a.category, n))
    fun short(n: Int): String = named(n, EpCode.short(a.category, n))
    private fun named(n: Int, plain: String) = EpisodeMerge.label(info[n]?.noText.orEmpty(), plain)

    /** Tulisan tombol utama: melanjutkan episode terakhir bila ada di riwayat. */
    fun playLabel(last: Int?): String {
        val seen = last?.takeIf { it in all }
        val n = seen ?: all.firstOrNull() ?: 1
        val ep = label(n).replace("Episode", "episode")
        return when { single -> if (seen != null) "Lanjutkan film" else "Putar film"; seen != null -> "Lanjutkan $ep"; else -> "Tonton $ep" }
    }
}
