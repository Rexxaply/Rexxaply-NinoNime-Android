import com.ninonime.app.data.NameBox
import com.ninonime.app.data.NameFont
import com.ninonime.app.data.NameFx
import com.ninonime.app.data.NameFxArt
import com.ninonime.app.data.NameLook
import com.ninonime.app.data.NamePen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NameLookTest {
    /** Mencatat semua yang digambar dan memastikan angkanya wajar. */
    private class Log : NamePen {
        val ops = StringBuilder(); var n = 0; var deep = 0
        private fun put(vararg v: Any) { n++; for (x in v) { if (x is Float) assertTrue("angka rusak", x.isFinite()); if (x is FloatArray) assertTrue(x.all { it.isFinite() }) }; ops.append(v.joinToString { if (it is FloatArray) it.joinToString() else it.toString() }).append('\n') }
        private fun stops(s: List<NamePen.Stop>) { assertTrue(s.size >= 2); assertTrue("urutan gradien", s.zipWithNext().all { (a, b) -> a.at <= b.at }); s.forEach { assertTrue(it.at in 0f..1f); assertTrue(it.a in 0f..1f) } }
        override fun text(color: Int, a: Float, dx: Float, dy: Float) = put(color, a, dx, dy)
        override fun paint(stops: List<NamePen.Stop>, x0: Float, y0: Float, x1: Float, y1: Float) { stops(stops); assertTrue("gradien tanpa panjang", x0 != x1 || y0 != y1); put(stops, x0, y0, x1, y1) }
        override fun halo(color: Int, r: Float, a: Float) { assertTrue(r > 0f); put(color, r, a) }
        override fun edge(color: Int, width: Float, a: Float) { assertTrue(width > 0f); put(color, width, a) }
        override fun inside(draw: () -> Unit) { deep++; assertTrue("lapisan bertumpuk", deep == 1); draw(); deep-- }
        override fun band(y0: Float, y1: Float, draw: () -> Unit) { assertTrue(y1 > y0); put(y0, y1); draw() }
        override fun letter(i: Int, dy: Float, draw: () -> Unit) { put(i, dy); draw() }
        override fun sheet(stops: List<NamePen.Stop>, x0: Float, y0: Float, x1: Float, y1: Float) { stops(stops); assertTrue(x0 != x1 || y0 != y1); put(stops, x0, y0, x1, y1) }
        override fun glow(x: Float, y: Float, r: Float, color: Int, a: Float, tall: Float, add: Boolean) = put(x, y, r, color, a, tall)
        override fun dot(x: Float, y: Float, r: Float, color: Int, a: Float) = put(x, y, r, color, a)
        override fun ring(x: Float, y: Float, r: Float, width: Float, color: Int, a: Float) = put(x, y, r, width, color, a)
        override fun rect(x: Float, y: Float, w: Float, h: Float, color: Int, a: Float) = put(x, y, w, h, color, a)
        override fun path(p: FloatArray, width: Float, color: Int, a: Float) { assertTrue(p.size >= 4 && p.size % 2 == 0); put(p, width, color, a) }
        override fun fill(p: FloatArray, color: Int, a: Float) { assertTrue(p.size >= 6 && p.size % 2 == 0); put(p, color, a) }
        override fun star(x: Float, y: Float, r: Float, color: Int, a: Float) = put(x, y, r, color, a)
        override fun petal(x: Float, y: Float, size: Float, squash: Float, turn: Float, color: Int, a: Float) = put(x, y, size, squash, turn, color, a)
        override fun glyph(c: Char, x: Float, y: Float, size: Float, color: Int, a: Float) = put(c, x, y, size, color, a)
    }

    private fun box(name: String, s: Float) = NameBox(name.length * s * .6f, s, FloatArray(name.length * 2) { (it / 2 + it % 2) * s * .6f }, name)
    private fun draw(fx: NameFx, t: Float, name: String = "Rexxaply", s: Float = 40f, dense: Float = 1f) = Log().also { NameFxArt.draw(NameLook(NameFont.PLAIN, fx), it, box(name, s), t, dense) }

    @Test fun `kode gaya bolak-balik sama, yang asing jadi nama biasa`() {
        for (f in NameFont.entries) for (x in NameFx.entries) for (c in x.ready + listOf(x.palette.map { 0x00FF10 })) { val l = NameLook(f, x, c); assertEquals(l, NameLook.parse(l.code)) }
        assertEquals("komik:api:FFE58A:00000A:F0401A", NameLook(NameFont.COMIC, NameFx.FIRE, 0xFFE58A, 10).code)
        for (s in listOf(null, "", "komik:api", "komik:api:FFFFFF", "komik:apa:FFFFFF:FFFFFF", "huruf:api:FFFFFF:FFFFFF", "komik:api:FFFFF:FFFFFF", "komik:api:gggggg:FFFFFF", "komik:api" + ":FFFFFF".repeat(6))) assertNull(NameLook.parse(s))
    }

    @Test fun `gaya dari versi pertama tetap tampil seperti dulu`() {
        // dua warna yang ikut tersimpan padahal efeknya belum bisa diwarnai tidak boleh mengubah warnanya
        assertEquals(NameLook(NameFont.COMIC, NameFx.FIRE), NameLook.parse("komik:api:FFFFFF:FFD36B")); assertEquals(NameFx.TOON.palette, NameLook.parse("komik:toon:FFFFFF:FFD36B")!!.colors)
        assertEquals(listOf(0x112233, 0x445566), NameLook.parse("komik:gradasi:112233:445566")!!.colors); assertEquals(listOf(0x112233), NameLook.parse("biasa:neon:112233:445566")!!.colors)
        for (x in NameFx.entries) { val n = NameLook(NameFont.PLAIN, x).code.split(':').size - 2; if (x.first) assertEquals(2, n) else assertTrue("$x", n in 3..5) }
    }

    @Test fun `tiap bagian efek benar-benar ikut warnanya`() {
        for (x in NameFx.entries) {
            assertEquals(x.parts.size, x.palette.size); assertTrue(x.palette.size in 1..5); assertEquals(x.palette, x.ready[0].let { if (x == NameFx.PLAIN) x.palette else it })
            fun ops(c: List<Int>) = (0..30).map { t -> Log().also { NameFxArt.draw(NameLook(NameFont.PLAIN, x, c), it, box("Rexxaply", 40f), t * .1f, 1f) }.ops.toString() }
            val plain = ops(x.palette)
            for (i in x.palette.indices) assertNotEquals("$x ${x.parts[i]}", plain, ops(x.palette.toMutableList().also { it[i] = 0x123456 }))
        }
    }

    @Test fun `semua efek aman digambar kapan pun, untuk nama sependek dan sepanjang apa pun`() {
        for (x in NameFx.entries) for (name in listOf("A", "Rexxaply", "Nama yang panjang sekali 30 huruf")) for ((s, d) in listOf(14f to .45f, 40f to .45f, 110f to 1f)) for (i in 0..120) {
            val n = draw(x, i * .37f + if (i == 120) 90_000f else 0f, name, s, d).n
            assertTrue("$x kosong", n > 0); assertTrue("$x terlalu berat: $n", n < 420)
        }
    }

    @Test fun `yang bergerak memang berubah, yang diam tidak`() {
        for (x in NameFx.entries) { val a = (0..60).map { draw(x, it * .1f).ops.toString() }.distinct().size; if (x.moves) assertTrue("$x diam", a > 5) else assertEquals("$x bergerak", 1, a) }
    }

    @Test fun `efek di chat lebih ringan`() {
        for (x in listOf(NameFx.FIRE, NameFx.SAKURA, NameFx.MATRIX, NameFx.GALAXY)) assertTrue("$x", draw(x, 3f, dense = .45f).n < draw(x, 3f).n)
        assertNotEquals(0, draw(NameFx.FIRE, 3f, dense = .45f).n)
    }

    @Test fun `daftar huruf, efek, dan levelnya sama dengan di server`() {
        val sql = generateSequence(java.io.File(".").absoluteFile) { it.parentFile }.map { java.io.File(it, "supabase/nn-gaya-nama.sql") }.first { it.exists() }.readText()
        val min = Regex("\"([a-z]+)\":(\\d+)").findAll(sql).associate { it.groupValues[1] to it.groupValues[2].toInt() }
        assertEquals(NameFx.entries.associate { it.id to it.min }, min)
        val fonts = Regex("'([a-z]+)'").findAll(sql.substringAfter("':', 1) not in (").substringBefore(")")).map { it.groupValues[1] }.toList()
        assertEquals(NameFont.entries.map { it.id }, fonts)
        assertTrue(NameFx.entries.filter { !it.special }.all { it.min == 1 })
    }
}
