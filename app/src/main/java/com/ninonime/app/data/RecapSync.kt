package com.ninonime.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Baris ringkas exp_log (gabungan NinoNime + Ninokuu) untuk agregasi rekap periodik. */
data class ExpLogRow(val kind: String, val amount: Int, val atIso: String)

/** Baris ringkas read_log (khusus bacaan komik Ninokuu) untuk rekap bacaan. */
data class ReadLogRow(val src: String, val id: String, val atIso: String)

/** Rentang kalender WIB untuk satu periode rekap ("week" | "month" | "year"). */
data class RecapPeriodWindow(val from: LocalDate, val to: LocalDate, val elapsedDays: Int, val chartSlots: Int)

/** Ringkasan metrik bersama (NinoNime + Ninokuu) dalam satu periode: perolehan EXP periodik dan hari aktif/login unik. */
data class SharedActivitySummary(val exp: Int, val activeDays: Int, val elapsedDays: Int)

/** Metrik khusus bacaan komik Ninokuu (terisolasi dari data tontonan NinoNime). */
data class ReadingRecapStats(val chapters: Int, val series: Int, val perDay: List<Int>, val top: List<Pair<String, Int>>)

/** Progres harian (sejak 00.00 WIB) untuk 4 sumber EXP bacaan Ninokuu. */
data class ReadingTodayProgress(
    val read: Int = 0, val readCap: Int = 100,
    val likeComic: Int = 0, val likeComicCap: Int = 20,
    val likeChapter: Int = 0, val likeChapterCap: Int = 30,
    val library: Int = 0, val libraryCap: Int = 20,
)

/**
 * Logika murni sinkronisasi Rekap Bacaan (Ninokuu) dan Rekap Tontonan (NinoNime):
 * - EXP dan Hari aktif/login dihitung dari sumber bersama (exp_log lintas NinoNime+Ninokuu + tanggal aktif baca/tonton) pada rentang kalender WIB yang sama.
 * - Metrik bacaan (chapter, series, grafik harian, top bacaan) tetap 100% terisolasi dari data tontonan.
 */
object RecapSync {
    val WIB: ZoneId = ZoneId.of("Asia/Jakarta")

    /** Hitung rentang tanggal WIB inklusif [from..to] beserta pembagi hari berjalan dan jumlah slot grafik. */
    fun window(period: String, today: LocalDate): RecapPeriodWindow = when (period) {
        "year" -> RecapPeriodWindow(today.withDayOfYear(1), today, today.dayOfYear, 12)
        "month" -> RecapPeriodWindow(today.withDayOfMonth(1), today, today.dayOfMonth, today.lengthOfMonth())
        else -> RecapPeriodWindow(today.minusDays((today.dayOfWeek.value - 1).toLong()), today, today.dayOfWeek.value, 7)
    }

    /** Tanggal mulai paling awal dari sekumpulan periode (menangani minggu berjalan yang melintasi awal bulan). */
    fun earliestStart(today: LocalDate, vararg periods: String): LocalDate =
        periods.map { window(it, today).from }.minOrNull() ?: window("week", today).from

    /** Awal hari [from] pukul 00:00 WIB dalam format ISO-8601 UTC (...Z) agar aman di query string REST Supabase. */
    fun sinceIso(from: LocalDate): String = from.atStartOfDay(WIB).toInstant().toString()

    /** Ubah timestamp ISO-8601 atau tanggal YYYY-MM-DD menjadi tanggal kalender WIB. */
    fun wibDateOf(raw: String): LocalDate? {
        val s = raw.trim()
        if (s.isEmpty()) return null
        if (s.length == 10 && s[4] == '-' && s[7] == '-') {
            return runCatching { LocalDate.parse(s) }.getOrNull()
        }
        return runCatching { OffsetDateTime.parse(s).atZoneSameInstant(WIB).toLocalDate() }.getOrNull()
            ?: runCatching { Instant.parse(s).atZone(WIB).toLocalDate() }.getOrNull()
            ?: runCatching { LocalDate.parse(s.take(10)) }.getOrNull()
    }

    /**
     * Hitung total EXP periodik dan jumlah hari aktif/login unik gabungan NinoNime + Ninokuu pada periode [period].
     * [expLogs] mencakup seluruh kind di exp_log (login, streak7, nn_watch, nn_episode, nn_like_ep, read, like_comic, like_chapter, library, dst.).
     * [extraActiveDates] menampung tanggal aktif tambahan (mis. dari read_log / nn_watch_log) agar hari baca/tonton tetap terhitung meski batas EXP harian sudah tercapai.
     */
    fun summarizeActivity(
        period: String,
        today: LocalDate,
        expLogs: List<ExpLogRow>,
        extraActiveDates: Iterable<LocalDate> = emptyList(),
    ): SharedActivitySummary {
        val w = window(period, today)
        var totalExp = 0L
        val activeDates = LinkedHashSet<LocalDate>()
        for (row in expLogs) {
            if (row.amount <= 0) continue
            val d = wibDateOf(row.atIso) ?: continue
            if (d.isBefore(w.from) || d.isAfter(w.to)) continue
            totalExp += row.amount.toLong()
            activeDates.add(d)
        }
        for (d in extraActiveDates) {
            if (!d.isBefore(w.from) && !d.isAfter(w.to)) activeDates.add(d)
        }
        val clampedExp = totalExp.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val active = activeDates.size.coerceAtMost(w.elapsedDays)
        return SharedActivitySummary(exp = clampedExp, activeDays = active, elapsedDays = w.elapsedDays)
    }

    /**
     * Hitung statistik khusus bacaan komik Ninokuu (chapter, series unik, grafik harian, top 3 komik) untuk [period].
     * Terisolasi murni pada [readLogs] — tidak mencampur data tontonan.
     */
    fun summarizeReading(
        period: String,
        today: LocalDate,
        readLogs: List<ReadLogRow>,
    ): ReadingRecapStats {
        val w = window(period, today)
        val inRange = ArrayList<Pair<LocalDate, ReadLogRow>>()
        for (r in readLogs) {
            val d = wibDateOf(r.atIso) ?: continue
            if (!d.isBefore(w.from) && !d.isAfter(w.to)) inRange.add(d to r)
        }
        val perDay = IntArray(w.chartSlots)
        val counts = LinkedHashMap<String, Int>()
        for ((d, r) in inRange) {
            val idx = if (period == "year") d.monthValue - 1 else ChronoUnit.DAYS.between(w.from, d).toInt()
            if (idx in perDay.indices) perDay[idx]++
            val k = r.src + "|" + r.id
            counts[k] = (counts[k] ?: 0) + 1
        }
        val top = counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(3)
            .map { it.key to it.value }
        return ReadingRecapStats(
            chapters = inRange.size,
            series = counts.size,
            perDay = perDay.toList(),
            top = top,
        )
    }

    /** Jumlah komik yang ditambahkan ke Koleksi pada periode [period], dari tanggal tambah ([addedAt]) tiap komik, dalam kalender WIB. */
    fun countCollectionAdded(period: String, today: LocalDate, addedAt: List<String>): Int {
        val w = window(period, today)
        return addedAt.count { raw -> wibDateOf(raw)?.let { !it.isBefore(w.from) && !it.isAfter(w.to) } == true }
    }

    /** Jumlah like komik + like chapter yang tercatat (baris exp_log kind like_comic / like_chapter) pada periode [period]. */
    fun countReadingLikes(period: String, today: LocalDate, expLogs: List<ExpLogRow>): Int {
        val w = window(period, today)
        var n = 0
        for (row in expLogs) {
            if (row.amount <= 0 || (row.kind != "like_comic" && row.kind != "like_chapter")) continue
            val d = wibDateOf(row.atIso) ?: continue
            if (!d.isBefore(w.from) && !d.isAfter(w.to)) n++
        }
        return n
    }

    /**
     * Hitung progres harian (reset 00.00 WIB) untuk 4 item EXP bacaan Ninokuu dari baris [expLogs]:
     * - read (maks 100/hari), like_comic (maks 20/hari), like_chapter (maks 30/hari), library (maks 20/hari).
     */
    fun summarizeReadingToday(today: LocalDate, expLogs: List<ExpLogRow>): ReadingTodayProgress {
        var read = 0
        var likeComic = 0
        var likeChapter = 0
        var library = 0
        for (row in expLogs) {
            if (row.amount <= 0) continue
            if (wibDateOf(row.atIso) != today) continue
            when (row.kind) {
                "read" -> read++
                "like_comic" -> likeComic++
                "like_chapter" -> likeChapter++
                "library" -> library++
            }
        }
        return ReadingTodayProgress(
            read = read.coerceAtMost(100), readCap = 100,
            likeComic = likeComic.coerceAtMost(20), likeComicCap = 20,
            likeChapter = likeChapter.coerceAtMost(30), likeChapterCap = 30,
            library = library.coerceAtMost(20), libraryCap = 20,
        )
    }
}
