import com.ninonime.app.data.GachaDeck
import com.ninonime.app.data.GachaMotion as M
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class GachaMotionTest {
    private fun span(a: Float, b: Float) = generateSequence(a) { it + .004f }.takeWhile { it < b }.toList()

    /** Permintaan pemilik: tidak ada getaran cepat. Tiap kartu bergerak pelan, tidak pernah bolak-balik cepat. */
    @Test fun pelanDanTanpaGetaran() {
        repeat(8) { seed ->
            val d = deck(seed)
            for (id in 0 until 5) {
                val p = span(M.GATHER, 5f).map { M.shuffle(d, id, id, it, false, Int.MAX_VALUE) }
                assertTrue(p.zipWithNext().all { (a, b) -> abs(a.x - b.x) < 3.2f && abs(a.y - b.y) < 1.2f && abs(a.rot - b.rot) < .4f })
                val back = p.zipWithNext { a, b -> b.x - a.x }.filter { abs(it) > .01f }.zipWithNext().count { (a, b) -> a * b < 0 }
                assertTrue("paling banyak sekitar dua kali balik arah per detik: $back", back <= 10)
            }
        }
    }

    @Test fun urutanDepanBelakangBergantiSaatTidakBersentuhan() {
        val wide = 150f * .80f / 2f
        repeat(20) { seed ->
            val d = deck(seed)
            for (n in 0 until 12) {
                assertEquals(listOf(0, 1, 2, 3, 4), d.slots(n).sorted())
                val now = (0 until 5).map { M.half(if (d.pile(n, it) < 0) -1 else 1, abs(d.pile(n, it)) - 1, 0f) }
                for (a in 0 until 5) for (b in 0 until 5) if (a != b && d.slot(n, a) < d.slot(n, b)) {
                    if (d.pile(n, a) * d.pile(n, b) > 0) assertTrue("di belahan yang sama urutannya tetap", d.slot(n + 1, a) < d.slot(n + 1, b))
                    else assertTrue(abs(now[a].x - now[b].x) > wide * 2f)
                }
                assertTrue("ada yang berubah", !d.slots(n).contentEquals(d.slots(n + 1)))
            }
        }
    }

    @Test fun kartuBerbalikSekaliLaluDiam() {
        assertFalse(M.front(M.flip(0f))); assertEquals(180f, M.flip(9f), .001f); assertTrue(M.front(M.flip(M.POP + .02f)))
        assertEquals(1, span(0f, 2f).map { M.front(M.flip(it)) }.zipWithNext().count { (a, b) -> a != b })
        assertTrue(span(.6f, .9f).maxOf(M::popScale) in 1.12f..1.18f); assertEquals(1f, M.popScale(6f), .001f)
        assertTrue(span(0f, 3f).zipWithNext().all { (a, b) -> abs(M.popScale(a) - M.popScale(b)) < .008f })
        assertEquals(0f, M.flash(.5f), 0f); assertEquals(1f, M.flash(M.POP), .001f); assertTrue(M.flash(2f) < .01f)
        assertEquals(1f, M.ring(9f, 1), 0f); assertTrue(M.rays(60f) in .19f..0.21f)
    }

    private fun near(a: M.Pose, b: M.Pose, by: Float = 6f) { assertEquals(a.x, b.x, by); assertEquals(a.y, b.y, by); assertEquals(a.rot, b.rot, by); assertEquals(a.scale, b.scale, .05f) }
    private fun deck(seed: Int) = java.util.Random(seed.toLong()).let { r -> GachaDeck(intArrayOf(0, 1, 2, 3, 4)) { r.nextInt(it) } }

    @Test fun yangDiambilBukanDariTengah() {
        repeat(50) { seed -> val d = deck(seed); for (id in 0 until 5) { val n = d.side(3, id); assertTrue(n >= 3 && d.slot(n, id) != M.MID) } }
        val s = GachaDeck.settle(intArrayOf(3, 0, 2, 4, 1), 3)
        assertEquals(M.MID, s[3]); assertEquals(listOf(0, 1, 2, 3, 4), s.sorted())
        assertEquals("yang paling belakang menepi ke luar", listOf(0, 4, 1, 3), listOf(s[1], s[4], s[2], s[0]))
    }

    @Test fun antarAdeganTidakMelompat() {
        for (seed in 0 until 12) {
            val home = intArrayOf(0, 1, 2, 3, 4); val r = java.util.Random(seed.toLong()); val d = GachaDeck(GachaDeck.gather(home)) { r.nextInt(it) }
            val chosen = seed % 5; val n = d.side(3, chosen); val end = d.slots(n); val to = GachaDeck.settle(end, chosen)
            for (id in 0 until 5) {
                near(M.idle(id, 0f), M.shuffle(d, id, home[id], 0f, false, Int.MAX_VALUE))
                near(M.shuffle(d, id, home[id], M.GATHER + n * M.STEP, false, n), M.pick(end[id], to[id], end[chosen], 0f), .1f)
                near(M.pick(end[id], to[id], end[chosen], M.PICK), M.reveal(to[id], 0f, 0f), .1f)
            }
            // tumpukan tidak pernah berganti urutan selagi dua kartu saling menindih, kecuali yang terpilih setelah celahnya terbuka
            val all = { q: Float -> (0 until 5).map { M.pick(end[it], to[it], end[chosen], q) } }
            val open = all(.49f); for (id in 0 until 5) if (end[id] > end[chosen]) assertTrue(open[id].x - open[chosen].x > 125f)
            assertTrue("terangkat dulu", open[chosen].y < M.fan(end[chosen]).y - 50f); assertTrue("lalu paling depan", all(.7f).let { p -> p.indices.maxByOrNull { p[it].z } == chosen })
            val rest = { p: List<M.Pose> -> (0 until 5).filter { it != chosen }.sortedBy { p[it].z } }
            assertEquals(rest(all(0f)), rest(all(M.PICK)))
            assertEquals((0 until 5).sortedBy { M.rest(home[it], 0f).z }, (0 until 5).sortedBy { d.slot(0, it) })
        }
        for (slot in listOf(0, 1, 3, 4)) { val r = M.reveal(slot, 9f, 0f); assertTrue(r.scale < .8f && r.z < 3f); assertEquals(180f, r.turn, .01f) }
    }

    /** Kartu kecil di sisi luar tidak pernah menutupi kartu yang lebih besar di sebelah dalamnya, baik masih "?" maupun sudah terbuka. */
    @Test fun kartuLuarSelaluDiBelakang() {
        for (turn in listOf(0f, 180f)) for ((luar, dalam) in listOf(0 to 1, 4 to 3)) {
            assertTrue(M.rest(luar, turn).z < M.rest(dalam, turn).z && M.rest(dalam, turn).z < M.rest(M.MID, turn).z)
            assertTrue(M.idle(luar, 1f).z < M.idle(dalam, 1f).z)
            for (r in span(0f, 4f)) assertTrue(M.reveal(luar, r, r).z < M.reveal(dalam, r, r).z && M.reveal(dalam, r, r).z < M.reveal(M.MID, r, r).z)
        }
        repeat(40) { seed ->
            val d = deck(seed); val hero = seed % 5; val n = d.side(2, hero); val from = d.slots(n); val to = GachaDeck.settle(from, hero)
            for (q in span(0f, M.PICK)) { val p = to.indices.associate { to[it] to M.pick(from[it], to[it], from[hero], q).z }; assertTrue(p.getValue(0) < p.getValue(1) && p.getValue(4) < p.getValue(3)) }
        }
    }

    @Test fun kilauTetapDiDalamKartu() {
        for (t in span(0f, 9f)) { val x = M.shine(t); assertTrue(x == -1f || x in 0f..1f); val y = M.idleShine(t); assertTrue(y == -1f || y in 0f..1f) }
    }
}
