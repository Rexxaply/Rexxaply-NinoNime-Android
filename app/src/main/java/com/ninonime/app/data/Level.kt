package com.ninonime.app.data

import androidx.compose.ui.graphics.Color

/**
 * Level & rank pengguna, sama persis dengan Ninokuu (app/js/store.js): naik dari Lv N butuh 100 + 40·N exp, maks Lv 99,
 * developer selalu Lv 99. [color] = warna lencana rank (css .rk-b tN di Ninokuu).
 */
data class LevelInfo(val lv: Int, val rank: String, val color: Color)

object Level {
    private class Rank(val name: String, val from: Int, val color: Long)

    private val RANKS = listOf(
        Rank("Peasant", 1, 0xFFC9D2E3), Rank("Apprentice", 13, 0xFFF0BE84), Rank("Adventurer", 25, 0xFFFF9A66),
        Rank("Fighter", 38, 0xFF6FD0FF), Rank("Paladin", 51, 0xFF4FE3B8), Rank("Archmage", 63, 0xFFC49BFF),
        Rank("Hero of Legend", 76, 0xFFFF8DBB), Rank("Dragon Emperor", 88, 0xFFF7C14E),
    )

    /** Tangga rank untuk halaman Level & Rank: nama, level awal–akhir, warna. */
    class Step(val name: String, val from: Int, val to: Int, val color: Color)
    val ladder: List<Step> get() = RANKS.mapIndexed { i, r -> Step(r.name, r.from, (RANKS.getOrNull(i + 1)?.from ?: 100) - 1, Color(r.color)) }

    private fun need(lv: Int) = 100L + lv * 40L

    /** Sisa exp di level ini: (exp yang sudah terkumpul di level ini, exp yang dibutuhkan untuk naik). Level 99 / developer: null (penuh). */
    fun progress(exp: Long, role: String): Pair<Long, Long>? {
        if (role == "developer") return null
        var lv = 1
        var e = exp.coerceAtLeast(0)
        while (lv < 99 && e >= need(lv)) { e -= need(lv); lv++ }
        return if (lv >= 99) null else e to need(lv)
    }

    fun of(exp: Long, role: String): LevelInfo {
        var lv = 1
        if (role == "developer") lv = 99
        else {
            var e = exp.coerceAtLeast(0)
            while (lv < 99 && e >= need(lv)) { e -= need(lv); lv++ }
        }
        val r = RANKS.last { lv >= it.from }
        return LevelInfo(lv, r.name, Color(r.color))
    }
}
