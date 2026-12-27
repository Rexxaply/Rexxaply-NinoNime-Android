import com.ninonime.app.data.komik.ChapterBatch
import com.ninonime.app.data.komik.ComicQueue
import com.ninonime.app.data.komik.KomikError
import com.ninonime.app.data.komik.QueuedComic
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking

class ChapterBatchTest {
    @Test fun oneBrokenChapterDoesNotStopTheRest() = runBlocking {
        val asked = ArrayList<Int>()
        val r = ChapterBatch.run((1..8).toList()) { _, ch -> asked += ch; if (ch == 3) throw KomikError("Terkunci"); true }
        assertEquals((1..8).toList(), asked)
        assertEquals(7, r.saved); assertEquals(listOf(3), r.failed); assertEquals("Terkunci", r.error)
    }

    @Test fun givesUpAfterThreeInARowAndReportsTheUntried() = runBlocking {
        val asked = ArrayList<Int>()
        val r = ChapterBatch.run((1..10).toList()) { _, ch -> asked += ch; if (ch >= 4) throw IOException("Unable to resolve host"); true }
        assertEquals((1..6).toList(), asked)
        assertEquals(3, r.saved); assertEquals((4..10).toList(), r.failed)
        assertEquals("", r.error)      // galat jaringan mentah tidak sampai ke pengguna
    }

    @Test fun successResetsTheStreak() = runBlocking {
        val r = ChapterBatch.run((1..9).toList()) { _, ch -> if (ch % 3 != 0) throw IOException(); true }
        assertEquals(3, r.saved); assertEquals(listOf(1, 2, 4, 5, 7, 8), r.failed)
    }

    @Test fun cancelIsNotAFailure() = runBlocking {
        val r = ChapterBatch.run((1..5).toList()) { _, ch -> ch < 3 }
        assertEquals(2, r.saved); assertTrue(r.failed.isEmpty())
        assertFailsWith<CancellationException> { ChapterBatch.run(listOf(1)) { _, _ -> throw CancellationException("x") } }
        Unit
    }

    @Test fun retriesOnlyPassingTrouble() = runBlocking {
        val waits = ArrayList<Long>(); var n = 0
        assertEquals("ok", ChapterBatch.retry({ it is IOException }, { waits += it }) { if (++n < 3) throw IOException() else "ok" })
        assertEquals(listOf(2_000L, 6_000L), waits)
        n = 0; assertFailsWith<IOException> { ChapterBatch.retry({ true }, {}) { n++; throw IOException() } }; assertEquals(3, n)
        n = 0; assertFailsWith<KomikError> { ChapterBatch.retry({ it is IOException }, {}) { n++; throw KomikError("Terkunci") } }; assertEquals(1, n)
        for (c in listOf(408, 429, 500, 503)) assertTrue(ChapterBatch.passing(c))
        for (c in listOf(401, 403, 404, 410)) assertFalse(ChapterBatch.passing(c))
    }

    @Test fun saysDoneOnlyWhenEverythingIsSaved() {
        assertEquals("Selesai · 8 chapter tersimpan", ChapterBatch.summary(8, 0, ""))
        assertEquals("7 chapter tersimpan, 1 gagal", ChapterBatch.summary(7, 1, "Terkunci"))
        assertEquals("Terkunci", ChapterBatch.summary(0, 1, "Terkunci"))
        assertEquals("5 chapter gagal diunduh", ChapterBatch.summary(0, 5, ""))
        assertEquals("", ChapterBatch.summary(0, 0, ""))
    }

    @Test fun queueSurvivesRestart() {
        val a = QueuedComic("komiku", "a/b", "Judul \"A\"", "https://x/c.jpg", "ZIP", true, listOf("id-1" to "1", "id-2" to "2.5"))
        val b = a.copy(id = "b", paused = false)
        assertEquals(ComicQueue(listOf(a), listOf(b)), ComicQueue.decode(ComicQueue(listOf(a), listOf(b)).encode()))
        assertEquals(ComicQueue(), ComicQueue.decode(ComicQueue(listOf(a.copy(chapters = emptyList()))).encode()))
    }

    @Test fun brokenQueueFileIsHarmless() {
        for (s in listOf("", "bukan json", "[]", "{}", """{"waiting":7}""", """{"waiting":[1,{"src":"k"}],"failed":null}""")) assertEquals(ComicQueue(), ComicQueue.decode(s))
        val ok = ComicQueue.decode("""{"waiting":[{"src":"k"},{"src":"k","id":"i","chapters":[["c1","1"],["rusak"],5]}]}""").waiting.single()
        assertEquals(listOf("c1" to "1"), ok.chapters); assertEquals("CBZ", ok.format)
    }
}
