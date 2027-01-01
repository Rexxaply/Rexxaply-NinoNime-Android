package com.ninonime.app.data

/** Aturan perayaan tamat yang murni (uji `FinishRulesTest`). */
object FinishRules {
    /** Bagian video yang dianggap selesai bila pemutarnya ditutup saat lagu penutup. */
    const val ENDING = .9f

    private val DONE = Regex("finish|complete|tamat", RegexOption.IGNORE_CASE)

    /** Judulnya sendiri sudah tamat. Yang statusnya tidak diketahui tidak dirayakan, karena episode terbarunya belum tentu yang terakhir. */
    fun ended(airing: Boolean, status: String) = !airing && DONE.containsMatchIn(status)

    /** Dirayakan bila episode [episode] yang terakhir dari [codes] dan sebagian besar episodenya memang ditonton ([watched]), bukan langsung lompat ke akhir. */
    fun due(ended: Boolean, episode: Int, codes: List<Int>, watched: Int): Boolean = ended && codes.size >= 2 && episode == codes.last() && watched * 10 >= codes.size * 7

    /** Lama menontonnya dalam hari, dihitung termasuk hari pertama. null = tidak diketahui kapan mulainya. */
    fun days(startDay: Long?, today: Long): Int? = startDay?.takeIf { it in 1..today }?.let { (today - it + 1).toInt() }

    fun line(count: Int, days: Int?): String = "$count episode selesai" + when {
        days == null -> "."
        days == 1 -> " dalam sehari."
        else -> " dalam $days hari."
    }

    /** Catatan "id:hari" berkoma, yang terbaru di depan dan paling banyak [max]. */
    fun note(raw: String, id: Int, day: Long, max: Int = 300): String = (listOf("$id:$day") + raw.split(',').filter { it.isNotEmpty() && it.substringBefore(':') != "$id" }).take(max).joinToString(",")
    fun read(raw: String, id: Int): Long? = raw.split(',').firstOrNull { it.substringBefore(':') == "$id" }?.substringAfter(':')?.toLongOrNull()
}
