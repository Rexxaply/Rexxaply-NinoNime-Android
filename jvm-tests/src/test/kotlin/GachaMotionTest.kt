import com.ninonime.app.data.GachaMotion as M
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class GachaMotionTest {
    private fun span(a: Float, b: Float) = generateSequence(a) { it + .004f }.takeWhile { it < b }.toList()

    @Test fun goyanganCepatDanMakinKencang() {
        val t = span(0f, 3f); val turns = t.zipWithNext().count { (a, b) -> M.shakeTurn(a) * M.shakeTurn(b) < 0 }
        assertTrue("berganti arah minimal 12 kali per detik: $turns", turns >= 36)
        val early = span(0f, .3f).maxOf { abs(M.shakeTurn(it)) }; val late = span(2f, 3f).maxOf { abs(M.shakeTurn(it)) }
        assertTrue(late > early * 1.5f); assertTrue("tidak sampai terbalik", late < 20f)
    }

    @Test fun kartuBerakhirMenghadapDepan() {
        assertFalse(M.front(M.flip(0f))); assertTrue(M.front(M.flip(9f))); assertEquals(540f, M.flip(9f), .001f)
        assertTrue("sempat menutup lagi selagi berputar", span(.4f, 1.1f).map { M.front(M.flip(it)) }.zipWithNext().count { (a, b) -> a != b } == 3)
        assertEquals(0f, M.chargeTurn(5f), 0f)
    }

    @Test fun meletupLaluDiam() {
        assertTrue(M.popScale(.41f) < .87f); assertTrue(span(.7f, .8f).maxOf(M::popScale) > 1.18f); assertEquals(1f, M.popScale(6f), .001f)
        assertTrue(span(0f, 3f).zipWithNext().all { (a, b) -> abs(M.popScale(a) - M.popScale(b)) < .03f })
        assertEquals(0f, M.flash(.5f), 0f); assertEquals(1f, M.flash(M.POP), .001f); assertTrue(M.flash(2f) < .01f)
        assertEquals(1f, M.ring(9f, 1), 0f); assertTrue(M.rays(60f) in .19f..0.21f)
    }

    @Test fun kartuSampingTertukarSaatTersembunyi() {
        span(0f, 3f).zipWithNext().filter { (a, b) -> M.swapped(a) != M.swapped(b) }.also { assertTrue(it.size >= 4) }.forEach { (a, _) -> assertTrue(M.spread(a) < .2f) }
        assertEquals(1f, M.spread(0f), .001f); assertEquals(1f, M.spreadPop(6f), .001f)
    }

    @Test fun kilauTetapDiDalamKartu() {
        for (t in span(0f, 9f)) { val x = M.shine(t); assertTrue(x == -1f || x in 0f..1f); val y = M.idleShine(t); assertTrue(y == -1f || y in 0f..1f) }
    }
}
