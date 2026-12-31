import com.ninonime.app.data.ChatWall
import com.ninonime.app.data.ChatWallArt
import com.ninonime.app.data.SettingsRules
import com.ninonime.app.data.WallPen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatWallTest {
    /** Mencatat gambarnya; angka yang tidak wajar langsung ketahuan. */
    private class Log : WallPen {
        val ops = ArrayList<List<Any>>()
        private fun add(name: String, a: Float, vararg v: Float) { assertTrue("$name $a", a in 0f..1f); assertTrue(name + v.toList(), v.all { it.isFinite() && it in -4_000f..8_000f }); ops += listOf(name, a) + v.toList() }
        override fun sky(stops: List<Pair<Float, Int>>, slant: Float) { assertEquals(0f, stops.first().first); assertEquals(1f, stops.last().first); add("sky", 1f, slant) }
        override fun glow(x: Float, y: Float, r: Float, color: Int, a: Float) { assertTrue(r > 0f); add("glow", a, x, y, r) }
        override fun dot(x: Float, y: Float, r: Float, color: Int, a: Float) = add("dot", a, x, y, r)
        override fun ring(x: Float, y: Float, r: Float, width: Float, color: Int, a: Float) = add("ring", a, x, y, r, width)
        override fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float, color: Int, a: Float) = add("line", a, x1, y1, x2, y2, width)
        override fun box(x: Float, y: Float, w: Float, h: Float, color: Int, a: Float) = add("box", a, x, y, w, h)
        override fun area(p: FloatArray, color: Int, a: Float, smooth: Boolean) { assertTrue(p.size >= 6 && p.size % 2 == 0); add("area", a, *p) }
        override fun art(d: String, x: Float, y: Float, turn: Float, scale: Float, color: Int, a: Float, stroke: Float) { assertTrue(scale > 0f); add("art", a, x, y, turn % 360f, scale, stroke) }
    }
    private val sizes = listOf(411f to 725f, 320f to 420f, 440f to 900f, 1280f to 700f)
    private fun back(w: ChatWall, s: Pair<Float, Float>) = Log().also { ChatWallArt.back(w, it, s.first, s.second) }.ops
    private fun front(w: ChatWall, s: Pair<Float, Float>, t: Float) = Log().also { ChatWallArt.front(w, it, s.first, s.second, t) }.ops

    @Test fun bawaannyaCoretanAnime() {
        assertEquals(ChatWall.DOODLE, ChatWall.of(null)); assertEquals(ChatWall.DOODLE, ChatWall.of("sudah-dihapus"))
        ChatWall.entries.forEach { assertEquals(it, ChatWall.of(it.id)); assertTrue(SettingsRules.valid("chat_wall", it.id)) }
        assertEquals(ChatWall.entries.size, ChatWall.entries.map { it.id }.toSet().size); assertTrue(!SettingsRules.valid("chat_wall", "lain"))
    }

    @Test fun semuaBisaDigambarDiSemuaUkuran() {
        for (w in ChatWall.entries) for (s in sizes) {
            val a = back(w, s); assertEquals("$w dimulai dari warna penuh", "sky", a.first()[0]); assertEquals("$w selalu sama", a, back(w, s)); assertTrue("$w ${a.size}", a.size < 6_000)
            for (t in listOf(0f, 2f, 37.3f, 911f, 3_599f)) assertTrue("$w ringan", front(w, s, t).size in (if (w.moves) 1 else 0)..(if (w.moves) 140 else 0))
        }
    }

    @Test fun yangBergerakMulusDanYangDiamTetapDiam() {
        for (w in ChatWall.entries) {
            if (!w.moves) { assertTrue(front(w, sizes[0], 5f).isEmpty()); continue }
            assertTrue("$w bergerak", front(w, sizes[0], 5f) != front(w, sizes[0], 6f))
        }
        // kelopak, lampion, dan kunang-kunang melayang pelan: tidak ada yang meloncat kecuali yang pindah dari tepi ke tepi
        for (w in listOf(ChatWall.SAKURA, ChatWall.LANTERN, ChatWall.FIREFLY)) for (n in 0 until 200) {
            val a = front(w, sizes[0], n / 30f); val b = front(w, sizes[0], (n + 1) / 30f); if (a.size != b.size) continue
            var far = 0; for (i in a.indices) if (a[i][0] == b[i][0] && a[i][0] in listOf("art", "dot") && Math.abs((a[i][3] as Float) - (b[i][3] as Float)) > 4f) far++
            assertTrue("$w: $far", far <= 2)
        }
    }

    @Test fun coretanYangBersebelahanBerbeda() {
        val n = ChatWallArt.DOODLES.size; assertEquals(n, ChatWallArt.DOODLES.toSet().size)
        for (y in 0..20) for (x in 0..20) { val me = (x * 4 + y * 6) % n; for ((dx, dy) in listOf(1 to 0, 0 to 1, 1 to 1)) assertTrue(me != ((x + dx) * 4 + (y + dy) * 6) % n) }
    }
}
