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

    @Test fun splitPanKeepsRemainderForList() {
        val w = 1000f; val s = 2f                                   // maxOffset = 500
        assertEquals(120f to 0f, ZoomMath.splitPan(100f, 20f, w, s))                // belum mentok: semua dipakai offset
        val (o1, r1) = ZoomMath.splitPan(480f, 70f, w, s)                           // melewati batas atas: 20 untuk offset, 50 sisa
        assertEquals(500f, o1, 0.001f); assertEquals(50f, r1, 0.001f)
        val (o2, r2) = ZoomMath.splitPan(-480f, -70f, w, s)
        assertEquals(-500f, o2, 0.001f); assertEquals(-50f, r2, 0.001f)
        val (o3, r3) = ZoomMath.splitPan(500f, 30f, w, s)                           // sudah di batas: semua jadi sisa
        assertEquals(500f, o3, 0.001f); assertEquals(30f, r3, 0.001f)
        val (o4, r4) = ZoomMath.splitPan(0f, 40f, w, 1f)                            // tanpa zoom: semua diteruskan ke daftar
        assertEquals(0f, o4, 0.001f); assertEquals(40f, r4, 0.001f)
    }

    @Test fun scrubMapping() {
        assertEquals(0f, ZoomMath.scrubRatio(0f, 1000f, 100f))
        assertEquals(1f, ZoomMath.scrubRatio(1000f, 1000f, 100f))
        assertEquals(0.5f, ZoomMath.scrubRatio(500f, 1000f, 100f), 0.001f)
        assertEquals(0 to 0f, ZoomMath.scrubTarget(0f, 11))
        assertEquals(10 to 0f, ZoomMath.scrubTarget(1f, 11))
        val (i, f) = ZoomMath.scrubTarget(0.25f, 11)                                 // 2.5
        assertEquals(2, i); assertEquals(0.5f, f, 0.001f)
        assertEquals(0 to 0f, ZoomMath.scrubTarget(0.7f, 1))
        assertEquals(0.25f, ZoomMath.scrubProgress(2, 0.5f, 11), 0.001f)
    }
}
