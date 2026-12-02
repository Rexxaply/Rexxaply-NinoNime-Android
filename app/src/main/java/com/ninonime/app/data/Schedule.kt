package com.ninonime.app.data

import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Satu baris jadwal. Jam tayang OPSIONAL karena tidak semua sumber punya jam pasti:
 * [airTimeWib] "HH:mm" (WIB) dan [airTimestampUtc] (epoch ms, minggu berjalan) keduanya null bila jamnya tidak diketahui.
 */
data class ScheduleItem(val anime: Anime, val airTimeWib: String? = null, val airTimestampUtc: Long? = null) {
    val timed get() = airTimeWib != null && airTimestampUtc != null
    /** SEKARANG: waktu sekarang berada di jendela [mulai, mulai + 60 menit). Kartu tanpa jam tidak pernah SEKARANG. */
    fun onAir(nowMs: Long) = airTimestampUtc?.let { nowMs >= it && nowMs < it + AIR_WINDOW_MS } == true
}

const val AIR_WINDOW_MS = 60L * 60 * 1000

/** Tanggal (WIB) hari [wibDay] (Minggu = 0) pada minggu berjalan Senin–Minggu. */
fun wibDateOf(wibDay: Int): LocalDate {
    val t = LocalDate.now(ZoneOffset.ofHours(7))
    return t.minusDays((t.dayOfWeek.value - 1).toLong()).plusDays(((wibDay + 6) % 7).toLong())
}

/**
 * Pencocokan jam tayang opsional: apakah [a] tayang pada hari WIB [wibDay]?
 * Ada jam → ScheduleItem berjam (hari dihitung setelah JST→WIB, bisa bergeser sehari). Tanpa jam → ScheduleItem tanpa jam
 * bila hari siarannya ([Broadcast.day]) sama dengan [wibDay]. Tidak cocok / tidak ada hari siaran → null.
 * [timeKnown] false memaksa perlakuan tanpa jam (sumber yang jamnya tidak bisa dipercaya).
 */
fun matchAir(a: Anime, wibDay: Int, timeKnown: Boolean = true): ScheduleItem? {
    val bc = a.bc ?: return null
    val slot = if (timeKnown) wibSlot(bc) else null
    if (slot != null) {
        if (slot.day != wibDay) return null
        val ts = wibDateOf(wibDay).atStartOfDay(ZoneOffset.ofHours(7)).plusMinutes(slot.min.toLong()).toInstant().toEpochMilli()
        return ScheduleItem(a, hhmm(slot.min), ts)
    }
    return if (JP_DAYS.indexOf(bc.day) == wibDay) ScheduleItem(a) else null
}

/** Berjam dulu (paling awal → malam), lalu yang tanpa jam di bagian bawah; urutan stabil. */
fun sortSchedule(l: List<ScheduleItem>): List<ScheduleItem> =
    l.sortedWith(compareBy<ScheduleItem> { it.airTimestampUtc == null }.thenBy { it.airTimestampUtc ?: 0L })
