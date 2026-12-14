import com.ninonime.app.data.ExpLogRow
import com.ninonime.app.data.ReadLogRow
import com.ninonime.app.data.RecapSync
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecapSyncTest {

    @Test
    fun weeklyAndMonthlyExpCombineNinoNimeAndNinokuuWithinPeriodOnly() {
        val today = LocalDate.of(2026, 12, 15) // Selasa (minggu berjalan: Sen 14 Des .. Sel 15 Des)
        val expLogs = listOf(
            // Di luar bulan Desember (harus diabaikan keduanya)
            ExpLogRow("login", 20, "2026-11-30T01:00:00+07:00"),
            ExpLogRow("nn_watch", 100, "2026-11-30T20:00:00+07:00"),
            // Awal bulan Des (masuk bulanan, TIDAK masuk mingguan)
            ExpLogRow("login", 15, "2026-12-01T08:00:00+07:00"),
            ExpLogRow("read", 25, "2026-12-05T19:00:00+07:00"),
            ExpLogRow("nn_episode", 30, "2026-12-10T21:00:00+07:00"),
            // Minggu berjalan (masuk mingguan & bulanan): gabungan NinoNime + Ninokuu + login
            ExpLogRow("login", 40, "2026-12-14T00:15:00+07:00"),
            ExpLogRow("nn_watch", 60, "2026-12-14T14:00:00+07:00"),
            ExpLogRow("read", 15, "2026-12-14T22:00:00+07:00"),
            ExpLogRow("login", 45, "2026-12-15T00:05:00+07:00"),
            ExpLogRow("streak7", 50, "2026-12-15T00:05:01+07:00"),
            ExpLogRow("like_comic", 5, "2026-12-15T01:00:00+07:00"),
            // Koreksi negatif (amount <= 0 tidak boleh mengurangi perolehan EXP atau menambah hari aktif)
            ExpLogRow("admin_adjust", -500, "2026-12-12T10:00:00+07:00"),
        )

        val week = RecapSync.summarizeActivity("week", today, expLogs)
        assertEquals(40 + 60 + 15 + 45 + 50 + 5, week.exp)
        assertEquals(2, week.activeDays)
        assertEquals(2, week.elapsedDays)

        val month = RecapSync.summarizeActivity("month", today, expLogs)
        assertEquals(15 + 25 + 30 + 40 + 60 + 15 + 45 + 50 + 5, month.exp)
        assertEquals(5, month.activeDays) // 1, 5, 10, 14, 15 Des (12 Des diabaikan karena amount <= 0)
        assertEquals(15, month.elapsedDays)
    }

    @Test
    fun activeDaysSyncAcrossLoginWatchAndReadWithoutDoubleCounting() {
        val today = LocalDate.of(2026, 12, 18) // Jumat (Sen 14 Des .. Jum 18 Des -> elapsed = 5)
        val expLogs = listOf(
            // Senin 14 Des: hanya login harian (tanpa baca / nonton)
            ExpLogRow("login", 20, "2026-12-14T07:00:00+07:00"),
            // Rabu 16 Des: baca komik + nonton anime di hari yang sama (tetap 1 hari aktif)
            ExpLogRow("read", 10, "2026-12-16T09:00:00+07:00"),
            ExpLogRow("nn_watch", 25, "2026-12-16T20:00:00+07:00"),
        )
        // Selasa 15 Des: baca ulang komik tanpa EXP baru (hanya di read_log)
        val readDates = setOf(LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 16))
        // Kamis 17 Des: nonton setelah batas EXP harian (hanya di nn_watch_log)
        val watchDates = setOf(LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 17))

        val forReadingRecap = RecapSync.summarizeActivity("week", today, expLogs, readDates + watchDates)
        val forWatchRecap = RecapSync.summarizeActivity("week", today, expLogs, watchDates + readDates)

        assertEquals(forReadingRecap, forWatchRecap)
        assertEquals(55, forReadingRecap.exp)
        assertEquals(4, forReadingRecap.activeDays) // 14, 15, 16, 17 Des
        assertEquals(5, forReadingRecap.elapsedDays)
    }

    @Test
    fun readingStatsStayIsolatedFromWatchDataAndRespectWibMidnight() {
        val today = LocalDate.of(2026, 12, 15) // Selasa
        val readLogs = listOf(
            // 2026-12-13 23:59:59 WIB -> Minggu lalu (di luar minggu berjalan)
            ReadLogRow("komiku", "solo", "2026-12-13T16:59:59Z"),
            // 2026-12-14 00:05:00 WIB -> Senin (hari indeks 0)
            ReadLogRow("komiku", "solo", "2026-12-13T17:05:00Z"),
            ReadLogRow("komiku", "solo", "2026-12-14T10:00:00+07:00"),
            // 2026-12-15 01:00:00 WIB -> Selasa (hari indeks 1)
            ReadLogRow("kiryuu", "nano", "2026-12-15T01:00:00+07:00"),
        )

        val stats = RecapSync.summarizeReading("week", today, readLogs)
        assertEquals(3, stats.chapters)
        assertEquals(2, stats.series)
        assertEquals(listOf(2, 1, 0, 0, 0, 0, 0), stats.perDay)
        assertEquals(listOf("komiku|solo" to 2, "kiryuu|nano" to 1), stats.top)
    }

    @Test
    fun earliestStartHandlesWeekCrossingMonthBoundary() {
        val wed = LocalDate.of(2026, 12, 2) // Rabu 2 Des: minggu mulai Sen 30 Nov, bulan mulai 1 Des
        assertEquals(LocalDate.of(2026, 11, 30), RecapSync.earliestStart(wed, "week", "month"))
        assertEquals("2026-11-29T17:00:00Z", RecapSync.sinceIso(LocalDate.of(2026, 11, 30)))
        assertTrue(RecapSync.wibDateOf("2026-12-15") == LocalDate.of(2026, 12, 15))
    }

    @Test
    fun readingTodayProgressCountsOnlyTodayWibAndRespectsCaps() {
        val today = LocalDate.of(2026, 12, 15)
        val logs = buildList {
            // Kemarin 23:59 WIB (harus diabaikan)
            add(ExpLogRow("read", 5, "2026-12-14T16:59:59Z"))
            add(ExpLogRow("like_comic", 5, "2026-12-14T23:50:00+07:00"))
            // Hari ini (reset 00:00 WIB -> 2026-12-14T17:00:00Z)
            repeat(3) { add(ExpLogRow("read", 5, "2026-12-14T17:05:00Z")) }
            repeat(2) { add(ExpLogRow("like_comic", 5, "2026-12-15T01:10:00+07:00")) }
            repeat(4) { add(ExpLogRow("like_chapter", 3, "2026-12-15T02:00:00+07:00")) }
            repeat(25) { add(ExpLogRow("library", 3, "2026-12-15T03:00:00+07:00")) } // melebihi cap 20
            // Aktivitas tontonan / negatif tidak boleh ikut dihitung ke 4 item bacaan
            add(ExpLogRow("nn_watch", 5, "2026-12-15T04:00:00+07:00"))
            add(ExpLogRow("read", 0, "2026-12-15T04:10:00+07:00"))
        }

        val p = RecapSync.summarizeReadingToday(today, logs)
        assertEquals(3, p.read)
        assertEquals(100, p.readCap)
        assertEquals(2, p.likeComic)
        assertEquals(20, p.likeComicCap)
        assertEquals(4, p.likeChapter)
        assertEquals(30, p.likeChapterCap)
        assertEquals(20, p.library) // ter-clamp di cap 20
        assertEquals(20, p.libraryCap)
    }
}
