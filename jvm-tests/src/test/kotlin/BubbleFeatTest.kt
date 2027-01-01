import com.ninonime.app.data.BubbleArt
import com.ninonime.app.data.BubbleFeat
import com.ninonime.app.data.BubbleShape
import com.ninonime.app.data.ChatWallArt
import com.ninonime.app.data.OwnWall
import com.ninonime.app.data.SettingsRules
import com.ninonime.app.data.WallMotion
import com.ninonime.app.data.WallPattern
import com.ninonime.app.data.WallPen
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BubbleFeatTest {
    /** Mencatat gambarnya; angka yang tidak wajar langsung ketahuan. */
    private class Log : WallPen {
        val ops = ArrayList<List<Any>>()
        private fun add(n: String, a: Float, vararg v: Float) { assertTrue(a in 0f..1f, "$n $a"); assertTrue(v.all { it.isFinite() }, n + v.toList()); ops += listOf(n, a) + v.toList() }
        override fun sky(stops: List<Pair<Float, Int>>, slant: Float) = add("sky", 1f, slant)
        override fun glow(x: Float, y: Float, r: Float, color: Int, a: Float) { assertTrue(r > 0f); add("glow", a, x, y, r) }
        override fun dot(x: Float, y: Float, r: Float, color: Int, a: Float) { assertTrue(r > 0f); add("dot", a, x, y, r) }
        override fun ring(x: Float, y: Float, r: Float, width: Float, color: Int, a: Float) = add("ring", a, x, y, r, width)
        override fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float, color: Int, a: Float) = add("line", a, x1, y1, x2, y2, width)
        override fun box(x: Float, y: Float, w: Float, h: Float, color: Int, a: Float) { assertTrue(w > 0f && h > 0f); add("box", a, x, y, w, h) }
        override fun area(p: FloatArray, color: Int, a: Float, smooth: Boolean) { assertTrue(p.size >= 6 && p.size % 2 == 0); add("area", a, *p) }
        override fun art(d: String, x: Float, y: Float, turn: Float, scale: Float, color: Int, a: Float, stroke: Float) { assertTrue(scale > 0f); add("art", a, x, y, turn, scale) }
    }

    /** Nomor dan syaratnya sama dengan yang diperiksa server. */
    @Test fun syaratnyaSamaDenganServer() {
        val sql = listOf("supabase/nn-bubble.sql", "../supabase/nn-bubble.sql").map(::File).first { it.exists() }.readText()
        val there = Regex("\\((\\d+), '([a-z]+)', (\\d+)\\)").findAll(sql.substringAfter("values (28").let { "(28$it" }.substringBefore(";")).map { it.destructured.let { (i, k, g) -> Triple(i.toInt(), k, g.toInt()) } }.toList()
        assertEquals(BubbleFeat.entries.map { Triple(it.index, it.kind.key, it.goal) }, there)
        assertEquals((28 until BubbleFeat.COUNT).toList(), BubbleFeat.entries.map { it.index }); assertTrue("p_v > ${BubbleFeat.COUNT - 1}" in sql)
        assertEquals("Tonton 10 episode sampai habis", BubbleFeat.POPCORN.need); assertNull(BubbleFeat.of(27)); assertEquals(BubbleFeat.KOI, BubbleFeat.of(43)); assertNull(BubbleFeat.of(44))
    }

    /** Di semua ukuran dan saat: angkanya wajar, hiasannya tidak menimpa pesan di atas atau bawahnya, dan cukup ringan untuk daftar yang bergerak. */
    @Test fun gambarnyaRapiDiSemuaUkuran() {
        for (f in BubbleFeat.entries) for ((w, h) in listOf(44f to 36f, 84f to 36f, 250f to 56f, 290f to 420f)) for (t in listOf(0f, BubbleArt.STILL, 3.43f, 61.7f, 3_599.9f) + (1..40).map { it * .37f }) {
            val a = Log().also { BubbleArt.inside(f, it, w, h, t) }.ops; val b = Log().also { BubbleArt.over(f, it, w, h, t) }.ops; val c = Log().also { BubbleArt.under(f, it, w, h, t) }.ops
            assertTrue(a.isNotEmpty() && b.size + c.size > 0, "$f"); assertTrue(a.size + b.size + c.size < 1_000, "$f $w x $h: ${a.size + b.size}")
            for (o in b) { val y = when (o[0]) { "dot", "box", "art" -> listOf(o[3] as Float); "area" -> o.drop(2).filterIndexed { i, _ -> i % 2 == 1 }.map { it as Float }; else -> emptyList() }; assertTrue(y.all { it in -15f..h + 5f }, "$f $w x $h t=$t $o") }
        }
    }

    @Test fun tepinyaUtuh() {
        for (s in BubbleShape.entries) for ((w, h) in listOf(20f to 20f, 84f to 36f, 290f to 420f)) { val l = BubbleArt.outline(s, w, h); assertTrue(l.size >= 8 && l.size % 2 == 0); for (i in l.indices step 2) assertTrue(l[i] in -1.5f..w + 1.5f && l[i + 1] in -1.5f..h + 1.5f, "$s ${l[i]} ${l[i + 1]}") }
    }

    @Test fun latarBuatanSendiri() {
        for (p in WallPattern.entries) for (m in WallMotion.entries) { val o = OwnWall(0x1B2438, 0xABCDEF, p.ordinal % 2 == 0, p, m); assertEquals(o, OwnWall.parse(o.code)); assertTrue(SettingsRules.valid("chat_wall_own", o.code), o.code) }
        for (s in listOf(null, "", "1B2438", "1b2438.ABCDEF.1.polos.diam", "1B2438.ABCDEF.2.polos.diam", "1B2438.ABCDEF.1.pola-baru.diam", "1B2438.ABCDEF.1.polos.terbang")) assertNull(OwnWall.parse(s), "$s")
        assertTrue(SettingsRules.valid("chat_wall_own", "")); assertTrue(!SettingsRules.valid("chat_wall_own", "ngawur"))
        assertTrue(SettingsRules.valid("chat_enter_plate", "")); assertTrue(SettingsRules.valid("chat_enter_plate", "0a1b2c3d-0000-4000-8000-0a1b2c3d4e5f")); assertTrue(!SettingsRules.valid("chat_enter_plate", "x"))
        for (p in WallPattern.entries) for ((w, h) in listOf(411f to 725f, 320f to 420f, 1280f to 700f)) { val l = Log().also { ChatWallArt.back(OwnWall.START.copy(pattern = p), it, w, h) }.ops; assertEquals("sky", l.first()[0]); assertTrue(l.size < 6_000, "$p ${l.size}") }
        for (m in WallMotion.entries) for (t in listOf(0f, 7.3f, 3_599f)) { val l = Log().also { ChatWallArt.front(m, it, 411f, 725f, t) }.ops; assertTrue(l.size in (if (m == WallMotion.NONE) 0 else 1)..140, "$m") }
    }

    /** Warna seterang apa pun digelapkan secukupnya, dan rona aslinya tidak hilang. */
    @Test fun warnaTerangTetapTerbaca() {
        fun lum(c: Int) = (.2126 * ((c shr 16) and 255) + .7152 * ((c shr 8) and 255) + .0722 * (c and 255)) / 255
        for (c in listOf(0xFFFFFF, 0xFFE14D, 0x66FFAA, 0xFF0000, 0x00FF00)) assertTrue(lum(ChatWallArt.calm(c)) <= .25, "%06X".format(c))
        assertEquals(0x1B2438, ChatWallArt.calm(0x1B2438)); assertNotEquals(ChatWallArt.calm(0xFFE14D), ChatWallArt.calm(0x66FFAA))
    }
}
