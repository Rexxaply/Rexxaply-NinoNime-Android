import com.ninonime.app.data.ProfileThemeMath as M
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProfileThemeMathTest {
    @Test fun hexValidation() {
        assertTrue(M.isHex("#E0242B")); assertTrue(M.isHex("#e0242b"))
        for (bad in listOf(null, "", "E0242B", "#E0242", "#E0242BB", "#GGGGGG", "red", " #E0242B")) assertFalse(M.isHex(bad), "$bad")
        assertEquals(0xE0242B, M.parse("#E0242B")); assertNull(M.parse("#12"))
        assertEquals("#00FF0A", M.hex(0x00FF0A))
    }
    @Test fun contrastExtremes() {
        assertEquals(21.0, M.contrast(0x000000, 0xFFFFFF), 0.01)
        assertEquals(1.0, M.contrast(0x777777, 0x777777), 0.001)
    }
    @Test fun readableSurfaceKeepsTextReadableForAnyColor() {
        // warna terang (putih, kuning, cyan pucat) tetap menghasilkan permukaan dengan teks utama berkontras >= 4.5
        for (c in listOf(0xFFFFFF, 0xFFFF00, 0xE0FFFF, 0xF2B33D, 0x00FF00, 0xFF00FF, 0x000000, 0xE0242B)) {
            for (k in listOf(.55, .7, 1.0)) assertTrue(M.contrast(M.surface(c, k), M.TEXT) >= 4.5, "c=${M.hex(c)} k=$k")
        }
    }
    @Test fun readableDoesNotChangeDarkColors() { assertEquals(0x141B27, M.readable(0x141B27)) }
    @Test fun accentVisibleOnDark() {
        assertTrue(M.contrast(M.visibleOnDark(0x000000), M.BG) >= 3.0)
        assertEquals(0xF2B33D, M.visibleOnDark(0xF2B33D))
    }
    @Test fun onColorPicksReadableText() {
        assertEquals(M.INK, M.onColor(0xF2B33D)); assertEquals(M.INK, M.onColor(0xFFFFFF))
        assertEquals(0xFFFFFF, M.onColor(0x1E3A5F))
    }
    @Test fun mixEndpoints() { assertEquals(0x102030, M.mix(0x102030, 0xFFFFFF, 0.0)); assertEquals(0xFFFFFF, M.mix(0x102030, 0xFFFFFF, 1.0)) }
}
