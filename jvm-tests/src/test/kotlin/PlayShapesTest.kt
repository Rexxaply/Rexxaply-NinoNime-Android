import com.ninonime.app.ui.player.PlayShapes
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class PlayShapesTest {
    private fun at(ms: Long) = FloatArray(PlayShapes.SIZE).also { PlayShapes.loader(ms, it) }
    private fun area(a: FloatArray, side: Int): Float { val n = PlayShapes.HALF; val o = side * n * 2; var s = 0f; for (i in 0 until n) { val j = (i + 1) % n; s += a[o + i * 2] * a[o + j * 2 + 1] - a[o + j * 2] * a[o + i * 2 + 1] }; return s / 2 }

    @Test fun `semua bentuk muat di kotaknya dan arah putarnya sama`() {
        for (a in listOf(PlayShapes.play, PlayShapes.pause, at(0), at(300), at(1_900), at(99_999))) {
            for (i in a.indices step 2) assertTrue(hypot(a[i], a[i + 1]) <= 1.02f)
            assertTrue(area(a, 0) > .2f && area(a, 1) > .2f)
        }
    }

    @Test fun `potongan tengah menempel saat putar dan memuat, terpisah saat jeda`() {
        for (a in listOf(PlayShapes.play, at(0), at(450), at(2_345))) { val h = PlayShapes.HALF * 2
            for (i in listOf(0, 110)) assertEquals(0f, a[i], .01f); assertEquals(0f, a[h], .01f) }
        assertTrue((0 until PlayShapes.HALF).all { PlayShapes.pause[it * 2] > .1f })
        assertTrue((0 until PlayShapes.HALF).all { PlayShapes.pause[PlayShapes.HALF * 2 + it * 2] < -.1f })
    }

    @Test fun `bentuk memuat dan putarannya berjalan mulus`() {
        var old = at(0); var spin = PlayShapes.spin(0)
        for (ms in 16L..8_000L step 16L) { val now = at(ms); for (i in now.indices) assertTrue(abs(now[i] - old[i]) < .06f); old = now
            val s = PlayShapes.spin(ms); assertTrue(s - spin in 0f..6f); spin = s }
        assertEquals(0f, PlayShapes.spin(0), 0f)
    }

    @Test fun `berhenti memuat selalu melanjutkan arah putaran`() {
        assertEquals(360f, PlayShapes.rest(200f, half = false), 0f); assertEquals(360f, PlayShapes.rest(200f, half = true), 0f)
        assertEquals(180f, PlayShapes.rest(30f, half = true), 0f); assertEquals(0f, PlayShapes.rest(0f, half = true), 0f)
        assertEquals(720f, PlayShapes.rest(723f, half = false), 0f)
    }
}
