import com.ninonime.app.data.ProfilePalette as P
import com.ninonime.app.data.ProfileThemeMath as M
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProfilePaletteTest {
    private fun flat(vararg c: Pair<Int, Int>) = c.flatMap { (rgb, n) -> List(n) { 0xFF000000.toInt() or rgb } }.toIntArray()
    private fun hue(rgb: Int) = P.lch(rgb).h
    private fun near(a: Double, b: Double, max: Double) = assertTrue(abs((a - b + 540) % 360 - 180) <= max, "$a jauh dari $b")

    @Test fun lchRoundTrip() { for (c in listOf(0x000000, 0xFFFFFF, 0xE0242B, 0x38BDF8, 0xF2B33D, 0x7E1D22)) assertEquals(M.hex(c), M.hex(P.rgb(P.lch(c)))) }

    @Test fun textIsReadableOnAnyColor() {
        // tiap 51 langkah per kanal = 216 warna, dipasangkan dengan kebalikannya
        for (r in 0..255 step 51) for (g in 0..255 step 51) for (b in 0..255 step 51) {
            val c = (r shl 16) or (g shl 8) or b
            val s = P.skin(assertNotNull(P.picked(c, c xor 0xFFFFFF)))
            for (bg in listOf(s.top, s.mid, s.bottom)) for (on in listOf(bg, M.mix(bg, s.panel, s.panelAlpha.toDouble()))) {
                assertTrue(M.contrast(s.text, on) >= 7.0, "teks ${M.hex(c)}"); assertTrue(M.contrast(s.soft, on) >= 5.0, "keterangan ${M.hex(c)}"); assertTrue(M.contrast(s.mute, on) >= 4.4, "redup ${M.hex(c)} ${M.contrast(s.mute, on)}")
            }
            assertTrue(M.contrast(s.button, s.onButton) >= 4.5, "tombol ${M.hex(c)}")
        }
    }

    @Test fun lightAndDarkFollowTheSource() {
        assertTrue(P.picked(0xFFD6E7, null)!!.light); assertFalse(P.picked(0xA6479E, null)!!.light); assertNull(P.picked(null, null))
        assertTrue(P.fromPixels(flat(0xFFE9F1 to 800, 0xF3A9C4 to 300))!!.light); assertFalse(P.fromPixels(flat(0x0B1030 to 800, 0x7A4AA8 to 300))!!.light)
    }

    @Test fun dominantHueWins() {
        val s = P.fromPixels(flat(0x1670AD to 900, 0xFFB25C to 400, 0x808080 to 600))!!
        near(hue(s.top), hue(0x1670AD), 12.0); near(hue(s.bottom), hue(0xFFB25C), 14.0)
        val one = P.fromPixels(flat(0x1670AD to 900, 0xE0242B to 6))!!; near(hue(one.bottom), hue(0x1670AD), 12.0)       // bercak kecil diabaikan
    }

    @Test fun greyTransparentAndEmpty() {
        assertNotNull(P.fromPixels(flat(0x505050 to 500))); assertNull(P.fromPixels(IntArray(0))); assertNull(P.fromPixels(IntArray(200) { 0x00FF0000 }))
    }
}
