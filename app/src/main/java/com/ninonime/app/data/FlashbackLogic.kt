package com.ninonime.app.data

import java.time.LocalDate
import java.time.YearMonth

/** Satu baris catatan tontonan (`nn_watch_log`). */
data class WatchRow(val day: LocalDate, val animeId: Int, val episode: Int, val title: String, val cover: String, val genres: String, val minutes: Int)

/** Tontonan di tanggal yang sama pada masa lalu. [whenLine] = "Sebulan lalu, 5 Desember". */
data class Flashback(val whenLine: String, val line: String, val animeId: Int, val title: String, val cover: String, val detail: String)

/** Kilas balik di Beranda (murni, uji `FlashbackTest`). */
object FlashbackLogic {
    private val MONTHS = listOf("Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember")
    private val ADULT = Regex("hentai|erotica|dewasa|18\\+", RegexOption.IGNORE_CASE)

    fun monthName(m: YearMonth) = "${MONTHS[m.monthValue - 1]} ${m.year}"

    /** Tanggal yang dilihat, dari yang paling lama. Tanggal 31 tidak dipaksakan ke bulan yang lebih pendek. */
    fun days(today: LocalDate): List<Pair<LocalDate, String>> =
        listOf(today.minusYears(2) to "Dua tahun lalu", today.minusYears(1) to "Setahun lalu", today.minusMonths(6) to "Enam bulan lalu", today.minusMonths(3) to "Tiga bulan lalu", today.minusMonths(1) to "Sebulan lalu")
            .filter { it.first.dayOfMonth == today.dayOfMonth }

    /** Yang paling lama dan ada tontonannya; null = hari ini tidak ada. Judul 18+ tidak pernah disebut. */
    fun pick(rows: List<WatchRow>, today: LocalDate): Flashback? {
        for ((d, label) in days(today)) {
            val best = rows.filter { it.day == d && it.minutes > 0 && it.title.isNotBlank() && !ADULT.containsMatchIn(it.genres) }.groupBy { it.animeId }.values.maxByOrNull { l -> l.sumOf { it.minutes } } ?: continue
            val eps = best.map { it.episode }.distinct().sorted(); val a = best.maxBy { it.episode }
            val line = when { eps.size >= 3 -> "Kamu maraton ${eps.size} episode dalam sehari"; eps.first() == 1 -> "Kamu baru mulai menonton ini"; else -> "Kamu sedang menonton ini" }
            return Flashback("$label, ${d.dayOfMonth} ${MONTHS[d.monthValue - 1]}", line, a.animeId, a.title, a.cover, span(eps) + " · " + time(best.sumOf { it.minutes }))
        }
        return null
    }

    /** "Episode 1 sampai 4", atau "Episode 2 dan 5" bila tidak berurutan. */
    fun span(eps: List<Int>): String = when {
        eps.size == 1 -> "Episode ${eps[0]}"
        eps.last() - eps.first() == eps.size - 1 && eps.size > 2 -> "Episode ${eps.first()} sampai ${eps.last()}"
        eps.size <= 3 -> "Episode " + eps.dropLast(1).joinToString(", ") + " dan ${eps.last()}"
        else -> "${eps.size} episode"
    }
    fun time(min: Int) = if (min < 60) "$min menit" else "${min / 60} jam" + if (min % 60 > 0) " ${min % 60} menit" else ""

    /** Bulan yang rekapnya ditawarkan di Beranda: bulan lalu, selama lima hari pertama. */
    fun fresh(today: LocalDate): YearMonth? = if (today.dayOfMonth <= 5) YearMonth.from(today).minusMonths(1) else null
}
