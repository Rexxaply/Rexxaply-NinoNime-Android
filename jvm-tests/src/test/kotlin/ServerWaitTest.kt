import com.ninonime.app.ui.player.ServerWait
import com.ninonime.app.ui.player.startPosition
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ServerWaitTest {
    private val start = 1_000L

    @Test fun silentServerRunsOutOfTime() {
        val w = ServerWait(start, silentMs = 12_000)
        assertEquals(12_000, w.left(start))
        assertEquals(1, w.left(start + 11_999))
        assertTrue(w.left(start + 12_000) <= 0)
    }

    /** Bug lama: ExoPlayer melapor isi sementara tepat saat media dipasang, lalu batas waktunya langsung dibatalkan. */
    @Test fun placeholderIsNotAnAnswer() {
        val w = ServerWait(start, silentMs = 6_000)
        w.timeline(empty = false, placeholder = true)
        w.timeline(empty = true, placeholder = false)
        assertFalse(w.ready)
        assertTrue(w.left(start + 6_000) <= 0)
    }

    @Test fun realTimelineEndsTheWait() {
        val w = ServerWait(start, silentMs = 6_000)
        w.timeline(empty = false, placeholder = true)
        w.timeline(empty = false, placeholder = false)
        assertTrue(w.ready)
        w.timeline(empty = true, placeholder = false)
        assertTrue(w.ready)
    }

    @Test fun answeringServerGetsMoreTimeButNotForever() {
        val w = ServerWait(start, silentMs = 6_000, readyMs = 25_000)
        w.answered(start + 5_000)
        assertEquals(24_000, w.left(start + 6_000))
        w.answered(start + 20_000)      // potongan berikutnya tidak memperpanjang lagi
        assertTrue(w.left(start + 30_000) <= 0)
        assertFalse(w.ready)
    }

    @Test fun positionSurvivesWebServer() {
        assertEquals(600_000, startPosition(resume = false, fromWeb = true, resumeMs = 600_000, playerMs = 0))      // WEB lalu server biasa
        assertEquals(610_000, startPosition(resume = false, fromWeb = false, resumeMs = 600_000, playerMs = 610_000))
        assertEquals(600_000, startPosition(resume = true, fromWeb = false, resumeMs = 600_000, playerMs = 0))
    }
}
