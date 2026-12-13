import com.ninonime.app.ui.player.SeekGesture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse

class SeekGestureTest {
    @Test fun deltaProportional() {
        assertEquals(100_000L, SeekGesture.deltaMs(1000f, 1000f))
        assertEquals(-50_000L, SeekGesture.deltaMs(-500f, 1000f))
        assertEquals(0L, SeekGesture.deltaMs(300f, 0f))
    }
    @Test fun previewClamped() {
        assertEquals(70_000L, SeekGesture.preview(60_000, 100f, 1000f, 600_000))      // +10 dtk
        assertEquals(0L, SeekGesture.preview(5_000, -900f, 1000f, 600_000))
        assertEquals(600_000L, SeekGesture.preview(590_000, 900f, 1000f, 600_000))
        assertEquals(42_000L, SeekGesture.preview(42_000, 500f, 1000f, 0))            // tanpa durasi: tetap
    }
    @Test fun edgeStart() {
        assertTrue(SeekGesture.isEdgeStart(10f, 1000f, 24f))
        assertTrue(SeekGesture.isEdgeStart(990f, 1000f, 24f))
        assertFalse(SeekGesture.isEdgeStart(500f, 1000f, 24f))
    }
    @Test fun fractionBounds() {
        assertEquals(0.5f, SeekGesture.fraction(50, 100))
        assertEquals(1f, SeekGesture.fraction(500, 100))
        assertEquals(0f, SeekGesture.fraction(5, 0))
    }
    @Test fun formats() {
        assertEquals("01:05", SeekGesture.clock(65_000, false))
        assertEquals("1:01:05", SeekGesture.clock(3_665_000, true))
        assertEquals("00:00", SeekGesture.clock(-5, false))
        assertEquals("02:15 / 24:00", SeekGesture.label(135_000, 1_440_000))
        assertEquals("0:02:15 / 1:30:00", SeekGesture.label(135_000, 5_400_000))
        assertEquals("+00:12", SeekGesture.deltaLabel(12_400))
        assertEquals("-00:08", SeekGesture.deltaLabel(-8_000))
        assertEquals("+00:00", SeekGesture.deltaLabel(0))
    }
    @Test fun scrubThrottle() {
        assertTrue(SeekGesture.shouldScrubSeek(1000, 0, 5_000, -1))          // seek pertama
        assertFalse(SeekGesture.shouldScrubSeek(1100, 1000, 6_000, 5_000))   // <250 ms
        assertTrue(SeekGesture.shouldScrubSeek(1250, 1000, 6_000, 5_000))
        assertFalse(SeekGesture.shouldScrubSeek(2000, 1000, 5_000, 5_000))   // tujuan sama: tidak perlu seek
    }
}

class SkipStackTest {
    private val S = com.ninonime.app.ui.player.SkipStack
    @Test fun stacksSameSide() {
        var s = S.tap(null, true, 0)
        assertEquals("+5s", S.label(s)); assertEquals(5_000L, s.totalMs)
        s = S.tap(s, true, 600); s = S.tap(s, true, 1_200)       // tiap ketukan memperpanjang jendela
        assertEquals("+15s", S.label(s)); assertEquals(15_000L, s.totalMs)
    }
    @Test fun windowExpiresResets() {
        val s = S.tap(null, false, 0)
        assertEquals("-5s", S.label(s)); assertEquals(-5_000L, s.totalMs)
        assertFalse(S.active(s, 700))
        assertEquals("-5s", S.label(S.tap(s, false, 700)))       // jendela habis → mulai lagi
    }
    @Test fun oppositeSideResets() {
        var s = S.tap(null, true, 0); s = S.tap(s, true, 100)
        s = S.tap(s, false, 200)
        assertEquals("-5s", S.label(s)); assertEquals(1, s.count)
    }
}
