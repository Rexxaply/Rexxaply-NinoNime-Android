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
}
