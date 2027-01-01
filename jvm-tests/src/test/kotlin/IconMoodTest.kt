import com.ninonime.app.data.IconMood
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IconMoodTest {
    private fun at(s: String) = LocalDateTime.parse(s)

    @Test fun hariBesar() {
        fun e(s: String) = IconMood.event(LocalDate.parse(s))
        assertEquals("tahunbaru", e("2026-12-31")); assertEquals("tahunbaru", e("2027-01-02")); assertNull(e("2027-01-03"))
        assertEquals("natal", e("2027-12-25")); assertNull(e("2027-12-27")); assertEquals("merdeka", e("2027-08-17"))
        // Ramadan 1448 H mulai sekitar 8 Februari 2027, Idulfitri sekitar 9 atau 10 Maret 2027
        assertNull(e("2027-02-05")); assertEquals("ramadan", e("2027-02-10")); assertEquals("ramadan", e("2027-03-07")); assertEquals("lebaran", e("2027-03-10")); assertNull(e("2027-03-14"))
    }

    @Test fun urutannya() {
        val day = at("2027-05-10T12:00:00")
        assertNull(IconMood.of(day, day.minusHours(5))); assertNull(IconMood.of(day, null))
        assertEquals("ngantuk", IconMood.of(at("2027-05-10T22:00:00"), day)); assertEquals("ngantuk", IconMood.of(at("2027-05-11T04:59:00"), day)); assertNull(IconMood.of(at("2027-05-11T05:00:00"), day))
        for ((d, id) in listOf(2L to "ngambek", 3L to "ngamuk", 6L to "ngamuk", 7L to "cuek", 29L to "cuek", 30L to "nangis", 400L to "nangis")) assertEquals(id, IconMood.of(day, day.minusDays(d)), "$d hari")
        assertEquals("natal", IconMood.of(at("2027-12-25T23:00:00"), at("2027-12-25T20:00:00"))); assertEquals("cuek", IconMood.of(at("2027-12-25T23:00:00"), at("2027-12-01T12:00:00")))
    }

    /** Mengikuti alarmnya dari satu waktu ke waktu berikutnya tidak pernah melewatkan pergantian ikon, dan selalu berakhir. */
    @Test fun alarmnyaTidakMelewatkanApaPun() {
        val last = at("2027-12-23T20:15:00"); var now = last; var sent = 0; val calls = ArrayList<LocalDateTime>(); var n = 0
        while (true) {
            val next = IconMood.next(now, last, sent, icons = true, calls = true) ?: break
            assertTrue(next.isAfter(now)); assertTrue(++n < 60)
            var t = now.plusMinutes(1); while (t.isBefore(next)) { assertEquals(IconMood.of(now, last), IconMood.of(t, last), "$t"); t = t.plusMinutes(7) }
            now = next; IconMood.due(now, last, sent)?.let { calls += now; sent = it + 1 }
        }
        assertEquals(4, calls.size); assertTrue(calls.all { it.hour == 19 && it.minute == 0 }); assertEquals(LocalDate.parse("2027-12-27"), calls[0].toLocalDate())
        assertNull(IconMood.next(now, last, sent, icons = true, calls = true))
    }

    @Test fun sapaanYangTerlewatTidakDitumpuk() {
        val last = at("2027-05-01T10:00:00")
        assertNull(IconMood.due(at("2027-05-04T18:00:00"), last, 0)); assertEquals(0, IconMood.due(at("2027-05-04T19:00:00"), last, 0)); assertNull(IconMood.due(at("2027-05-04T19:05:00"), last, 1))
        assertEquals(2, IconMood.due(at("2027-05-20T08:00:00"), last, 0)); assertNull(IconMood.due(at("2027-05-20T08:00:00"), last, 3))
        assertNull(IconMood.next(at("2027-07-01T08:00:00"), last, 4, icons = true, calls = true)); assertNotNull(IconMood.next(at("2027-05-02T08:00:00"), null, 0, icons = true, calls = true))
        assertNull(IconMood.next(at("2027-05-02T08:00:00"), last, 0, icons = false, calls = false))
    }

    @Test fun kalimatnya() {
        assertEquals(listOf("ngamuk", "cuek", "cuek", "nangis"), IconMood.CALLS.indices.map(IconMood::face))
        for (n in IconMood.CALLS.indices) for (k in -3..6) for (t in listOf("", "Kota Hujan")) IconMood.words(n, t, if (t.isEmpty()) 0 else 5, k).let { (a, b) -> assertTrue(a.isNotBlank() && b.isNotBlank()); assertTrue("  " !in b && "episode 0" !in b && !b.startsWith(" "), b) }
        assertTrue("Kota Hujan episode 5" in IconMood.words(0, "Kota Hujan", 5, 0).second)
    }
}
