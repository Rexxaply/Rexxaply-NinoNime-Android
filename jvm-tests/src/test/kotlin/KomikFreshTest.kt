import com.ninonime.app.data.komik.KomikFresh
import com.ninonime.app.data.komik.KomikLatest
import com.ninonime.app.data.komik.readAllPages
import java.io.IOException
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class KomikFreshTest {
    private val now = Instant.parse("2026-12-27T12:00:00Z").toEpochMilli()
    private val hour = 3_600_000L
    private fun ago(ms: Long) = Instant.ofEpochMilli(now - ms).toString()
    private fun rel(ms: Long, ch: String = "10") = KomikLatest(ch, ago(ms), "manga")

    @Test fun badgeOnlyUnder24Hours() {
        for (ms in listOf(0L, 60_000L, hour, 23 * hour, 24 * hour - 1_000, 24 * hour - 1)) assertTrue(KomikFresh.isNew(rel(ms), now), "$ms")
        for (ms in listOf(24 * hour, 24 * hour + 1, 25 * hour, 72 * hour, 400 * hour)) assertFalse(KomikFresh.isNew(rel(ms), now), "$ms")
    }

    @Test fun unknownReleaseTimeIsNeverNew() {
        assertFalse(KomikFresh.isNew(null, now))
        for (at in listOf("", "kemarin", "2026-13-99")) assertFalse(KomikFresh.isNew(KomikLatest("1", at, ""), now), at)
    }

    @Test fun futureTimeOnlyWithinClockError() {
        assertTrue(KomikFresh.isNew(rel(-10 * 60_000L), now))
        assertFalse(KomikFresh.isNew(rel(-5 * hour), now))
    }

    @Test fun timeZoneIsRespected() {
        assertTrue(KomikFresh.isNew(KomikLatest("1", "2026-12-26T19:00:01+07:00", ""), now))      // 12:00:01 UTC kemarin
        assertFalse(KomikFresh.isNew(KomikLatest("1", "2026-12-26T19:00:00+07:00", ""), now))
    }

    /** Server baru saja mengecek chapter lama: tidak boleh menjadi NEW UPDATE. */
    @Test fun serverCheckTimeIsNeverUsed() {
        val old = rel(400 * hour)
        val told = KomikFresh.fromServer(old, "11", 11.0)!!
        assertEquals("11", told.ch); assertEquals(old.at, told.at); assertTrue(told.wait)
        assertFalse(KomikFresh.isNew(told, now))
        val first = KomikFresh.fromServer(null, "11", 11.0)!!
        assertEquals("", first.at); assertFalse(KomikFresh.isNew(first, now))
        val real = KomikFresh.fromSource(told, "11", ago(2 * hour), "")
        assertFalse(real.wait); assertEquals("manga", real.type); assertTrue(KomikFresh.isNew(real, now))
    }

    @Test fun serverNewsNeverGoesBackwards() {
        assertNull(KomikFresh.fromServer(rel(hour), "10", 10.0))
        assertNull(KomikFresh.fromServer(rel(hour), "9", 9.0))
        assertNull(KomikFresh.fromServer(rel(hour), "", null))
        assertEquals("10.5", KomikFresh.fromServer(rel(hour), "10.5", null)!!.ch)
    }

    @Test fun staleSourcePageKeepsWaiting() {
        val told = KomikFresh.fromServer(rel(400 * hour), "11", 11.0)!!
        val same = KomikFresh.fromSource(told, "10", ago(400 * hour), "")
        assertEquals("11", same.ch); assertTrue(same.wait)
    }

    @Test fun orderFollowsReleaseTime() {
        val latest = mapOf("lama" to rel(400 * hour), "baru" to rel(hour), "kemarin" to rel(30 * hour))
        val added = mapOf("lama" to ago(0), "baru" to ago(900 * hour), "kemarin" to ago(900 * hour), "asing1" to ago(50 * hour), "asing2" to ago(1 * hour))
        val got = KomikFresh.order(added.keys.toList(), { latest[it] }, { added.getValue(it) }, { it })
        assertEquals(listOf("baru", "kemarin", "lama", "asing2", "asing1"), got)
        assertEquals(listOf("A", "b", "C"), KomikFresh.order(listOf("C", "b", "A"), { rel(hour) }, { "" }, { it }))
    }

    @Test fun savedLineRoundTrips() {
        for (l in listOf(rel(hour), rel(hour).copy(wait = true), KomikLatest("1", "", ""))) assertEquals("komiku|a" to l, KomikFresh.parse(KomikFresh.line("komiku|a", l)))
        assertEquals("k|i" to KomikLatest("5", "x", "manga"), KomikFresh.parse("k|i\t5\tx\tmanga"))      // simpanan versi lama
        assertNull(KomikFresh.parse("rusak"))
    }

    @Test fun readsPastTheThousandRowLimit() = runBlocking {
        val all = (1..2274).toList(); val asked = ArrayList<Int>()
        assertEquals(all, readAllPages(500, 20_000) { o -> asked += o; all.drop(o).take(500) })
        assertEquals(listOf(0, 500, 1000, 1500, 2000), asked)
        assertEquals(1000, readAllPages(500, 1_000) { o -> all.drop(o).take(500) }.size)
        assertEquals(emptyList(), readAllPages(500, 1_000) { emptyList<Int>() })
        assertFailsWith<IOException> { readAllPages(500, 20_000) { o -> if (o > 0) throw IOException() else all.take(500) } }
        Unit
    }
}
