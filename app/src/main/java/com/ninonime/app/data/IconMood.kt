package com.ninonime.app.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Month
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit

/**
 * Ikon aplikasi yang berubah sendiri dan sapaan saat lama tidak dibuka (murni, uji `IconMoodTest`). Urutannya: lama tidak dibuka, hari besar,
 * malam, lalu ikon pilihan pengguna. [id] = `AppIcon.id`, null = ikon pilihannya sendiri.
 */
object IconMood {
    /** Makin lama tidak dibuka: ngambek, ngamuk, membelakangi, lalu sedih. Urut dari yang paling lama. */
    private val AWAY = listOf(30L to "nangis", 7L to "cuek", 3L to "ngamuk", 2L to "ngambek")
    private const val NIGHT = 22
    private const val MORNING = 5
    /** Sapaannya makin jarang, lalu berhenti: yang memang sudah tidak memakai aplikasinya tidak terus diganggu. */
    val CALLS = listOf(3L, 7L, 14L, 30L)
    private val HOUR = LocalTime.of(19, 0)

    /** Hari besar pada tanggal [d]. Ramadan dan Idulfitri dihitung dari kalender Hijriah, jadi bisa selisih sehari dari penetapan pemerintah. */
    fun event(d: LocalDate): String? {
        val day = d.dayOfMonth
        when (d.month) {
            Month.DECEMBER -> if (day in 24..26) return "natal" else if (day == 31) return "tahunbaru"
            Month.JANUARY -> if (day <= 2) return "tahunbaru"
            Month.AUGUST -> if (day in 16..17) return "merdeka"
            else -> Unit
        }
        val h = runCatching { HijrahDate.from(d) }.getOrNull() ?: return null
        return when (h.get(ChronoField.MONTH_OF_YEAR)) { 9 -> "ramadan"; 10 -> if (h.get(ChronoField.DAY_OF_MONTH) <= 3) "lebaran" else null; else -> null }
    }

    /** [last] = terakhir kali aplikasinya ditinggalkan; null = belum pernah tercatat. */
    fun of(now: LocalDateTime, last: LocalDateTime?): String? {
        val away = if (last == null) 0 else ChronoUnit.DAYS.between(last, now)
        return AWAY.firstOrNull { away >= it.first }?.second ?: event(now.toLocalDate()) ?: if (now.hour >= NIGHT || now.hour < MORNING) "ngantuk" else null
    }

    /** Waktu sapaan ke-[n] untuk yang terakhir membuka pada [last]: pukul 19.00 di hari itu. */
    private fun call(last: LocalDateTime, n: Int): LocalDateTime = last.plusDays(CALLS[n]).let { t -> t.toLocalDate().atTime(HOUR).let { if (it.isBefore(t)) it.plusDays(1) else it } }

    /** Sapaan yang waktunya sudah tiba; [sent] = banyaknya yang sudah dikirim sejak [last]. Yang terlewat (HP mati) tidak ditumpuk: hanya yang terakhir. */
    fun due(now: LocalDateTime, last: LocalDateTime, sent: Int): Int? = CALLS.indices.lastOrNull { it >= sent && !call(last, it).isAfter(now) }

    /** Kapan perlu diperiksa lagi: pergantian ikon ([icons]) atau sapaan ([calls]) berikutnya. null = tidak ada lagi. */
    fun next(now: LocalDateTime, last: LocalDateTime?, sent: Int, icons: Boolean, calls: Boolean): LocalDateTime? {
        val l = ArrayList<LocalDateTime>()
        if (icons) {
            // ikon hanya bisa berubah di salah satu waktu ini; selama ditinggal lama, jam dan hari besar tidak berpengaruh
            val d = now.toLocalDate()
            if (last == null || ChronoUnit.DAYS.between(last, now) < AWAY.last().first) l += listOf(d.atTime(MORNING, 0), d.atTime(NIGHT, 0), d.plusDays(1).atStartOfDay(), d.plusDays(1).atTime(MORNING, 0))
            if (last != null) AWAY.forEach { l += last.plusDays(it.first) }
        }
        if (calls && last != null) for (i in sent until CALLS.size) l += call(last, i)
        return l.filter { it.isAfter(now) }.minOrNull()
    }

    /** Ikon yang menemani sapaan ke-[n]. */
    fun face(n: Int): String = AWAY.first { CALLS[n] >= it.first }.second

    /** Judul dan isi sapaan ke-[n]. [title] dan [ep] = tontonan terakhirnya, kosong bila tidak ada. [pick] memilih kalimatnya. */
    fun words(n: Int, title: String, ep: Int, pick: Int): Pair<String, String> {
        val watched = title.isNotBlank(); val stop = if (ep > 0) "$title episode $ep" else title
        val l = when (n) {
            0 -> listOf(
                "Hmph!" to if (watched) "Tiga hari nggak nongol. $stop kamu tinggal begitu aja?" else "Tiga hari nggak nongol. Aku nungguin, tahu.",
                "Aku ngambek" to if (watched) "Katanya mau lanjut $title. Mana?" else "Kamu janji mau nonton lagi. Mana?",
                "Kamu ke mana aja?" to if (watched) "Kamu berhenti di $stop. Aku jagain tempatnya dari tiga hari lalu." else "Popcorn-ku sudah dingin nungguin kamu.",
            )
            1 -> listOf(
                "Seminggu. SEMINGGU!" to if (watched) "$title pasti sudah lupa wajahmu." else "Aku sampai nonton sendirian.",
                "Aku nggak mau lihat kamu" to "Seminggu nggak dibuka. Jelasin dulu, baru aku balik badan.",
                "Lihat ikonku. Aku membelakangi kamu" to "Satu episode aja, nanti aku baikan.",
            )
            2 -> listOf(
                "Oke. Fine." to if (watched) "Dua minggu. $stop aku tonton duluan, ya." else "Dua minggu. Aku nonton duluan, ya.",
                "Dua minggu, lho" to "Aku sudah capek ngambek. Balik, dong.",
            )
            else -> listOf(
                "Ini pesan terakhirku" to "Aku nggak akan ganggu lagi. Kalau kangen, aku tetap di sini.",
                "Sebulan tanpa kamu" to "Aku berhenti manggil, tapi riwayat tontonanmu tetap kusimpan.",
            )
        }
        return l[Math.floorMod(pick, l.size)]
    }
}
