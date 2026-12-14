import com.ninonime.app.data.komik.ZoomMath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ZoomMathTest {
    @Test fun maxOffsetFollowsScale() {
        assertEquals(0f, ZoomMath.maxOffset(1080f, 1f))
        assertEquals(810f, ZoomMath.maxOffset(1080f, 2.5f), 0.001f)
        assertEquals(3780f, ZoomMath.maxOffset(1080f, 8f), 0.001f)
        assertEquals(0f, ZoomMath.maxOffset(1080f, 0.8f))      // di bawah 1× tidak ada ruang geser
    }

    @Test fun clampKeepsComicInsideEdges() {
        assertEquals(810f, ZoomMath.clampOffset(5000f, 1080f, 2.5f), 0.001f)
        assertEquals(-810f, ZoomMath.clampOffset(-5000f, 1080f, 2.5f), 0.001f)
        assertEquals(120f, ZoomMath.clampOffset(120f, 1080f, 2.5f), 0.001f)
    }

    @Test fun focalPointStaysUnderFinger() {
        val w = 1080f; val focal = 900f; val s0 = 1f; val s1 = 2.5f
        val t1 = ZoomMath.focalOffset(0f, focal, w, s1 / s0)
        // titik komik yang tadinya di bawah jari: p = tengah + (focal − tengah − t) / s
        val p = w / 2f + (focal - w / 2f - 0f) / s0
        val screenAfter = w / 2f + (p - w / 2f) * s1 + t1
        assertEquals(focal, screenAfter, 0.001f)
        // juga saat sudah bergeser & diperbesar lagi
        val t2 = ZoomMath.focalOffset(t1, 200f, w, 1.6f)
        val p2 = w / 2f + (200f - w / 2f - t1) / s1
        assertEquals(200f, w / 2f + (p2 - w / 2f) * (s1 * 1.6f) + t2, 0.001f)
    }

    @Test fun rubberIsResistiveBoundedAndOdd() {
        assertEquals(0f, ZoomMath.rubber(0f, 120f))
        val a = ZoomMath.rubber(50f, 120f); val b = ZoomMath.rubber(100f, 120f); val c = ZoomMath.rubber(10_000f, 120f)
        assertTrue(a > 0f && b > a && c > b)
        assertTrue(c < 120f)                                      // tak pernah melewati batas tarik
        assertTrue(b - a < a)                                     // tarikan makin berat
        assertEquals(-a, ZoomMath.rubber(-50f, 120f), 0.0001f)
    }

    @Test fun elasticScaleOnlyOutsideBounds() {
        assertEquals(2f, ZoomMath.elasticScale(2f))
        assertEquals(8f, ZoomMath.MAX_SCALE)
        assertTrue(ZoomMath.elasticScale(0.5f) < 1f && ZoomMath.elasticScale(0.5f) >= 0.95f)   // zoom-out elastis paling jauh 0.95
        assertTrue(ZoomMath.elasticScale(0.0f) >= 0.95f)
        assertTrue(ZoomMath.elasticScale(12f) > 8f && ZoomMath.elasticScale(12f) < 8.6f)
        assertEquals(6f, ZoomMath.elasticScale(6f))
        assertEquals(8f, ZoomMath.settleScale(8.4f))
        assertEquals(1f, ZoomMath.settleScale(0.9f))
    }

    @Test fun doubleTapToggles() {
        assertEquals(2.5f, ZoomMath.doubleTapTarget(1f))
        assertEquals(1f, ZoomMath.doubleTapTarget(2.5f))
        assertEquals(2f, ZoomMath.doubleTapTarget(1f, 2f))
    }
}
