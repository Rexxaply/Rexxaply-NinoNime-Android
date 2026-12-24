package com.ninonime.app.ui.player

/** Satu baris di lembar "Pilih Resolusi": entri server ([Stream] = indeks stream) atau resolusi di dalam satu stream adaptif ([Track] = indeks pilihan). */
sealed interface ResRow {
    data class Stream(val index: Int) : ResRow
    data class Track(val index: Int) : ResRow
}

private val RES_LABEL = Regex("""(\d{3,4})\s*p""", RegexOption.IGNORE_CASE)

/**
 * Isi lembar "Pilih Resolusi" sebagai SATU daftar, tiap resolusi sekali.
 * [indices] = stream server aktif (satu per resolusi) dengan label [labelOf]; [heights] = pilihan yang dibaca pemutar dari video yang sedang
 * dimuat (0 = Otomatis). Berkas MP4 biasa juga dilaporkan pemutar sebagai "Otomatis" + satu resolusi; itu bukan pilihan, jadi diabaikan.
 * Pilihan pemutar hanya dipakai bila videonya benar-benar adaptif (≥ 2 resolusi) dan server tidak menyebut resolusi stream itu sendiri.
 */
fun resolutionRows(indices: List<Int>, labelOf: (Int) -> String, current: Int, heights: List<Int>): List<ResRow> {
    fun num(i: Int) = RES_LABEL.find(labelOf(i))?.groupValues?.get(1)?.toIntOrNull() ?: 0
    val adaptive = heights.count { it > 0 } >= 2
    if (indices.isEmpty()) return heights.indices.filter { adaptive || heights[it] > 0 }.map { ResRow.Track(it) }
    if (!adaptive || current !in indices || (indices.size > 1 && num(current) > 0)) return indices.map { ResRow.Stream(it) }
    val listed = indices.filter { it != current }.map(::num).toSet()
    return indices.flatMap { i ->
        if (i != current) listOf(ResRow.Stream(i)) else heights.indices.filter { heights[it] == 0 || heights[it] !in listed }.map { ResRow.Track(it) }
    }
}
