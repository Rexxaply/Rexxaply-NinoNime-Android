import com.ninonime.app.data.ColorPick as C
import com.ninonime.app.data.ColorPick.Format.HEX
import com.ninonime.app.data.ColorPick.Format.HSL
import com.ninonime.app.data.ColorPick.Format.RGB
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ColorPickTest {
    private val all = buildList { for (r in 0..255 step 15) for (g in 0..255 step 15) for (b in 0..255 step 15) add((r shl 16) or (g shl 8) or b) }

    @Test fun hsvRoundTrip() { for (c in all) assertEquals(c, C.rgb(C.hsv(c))) }

    @Test fun textRoundTrip() {
        for (c in all) {
            assertEquals(c, C.parse(C.text(c, HEX), HEX)); assertEquals(c, C.parse(C.text(c, RGB), RGB))
            // HSL ditulis bulat, jadi boleh meleset sedikit
            val back = C.parse(C.text(c, HSL), HSL)!!
            for (s in listOf(16, 8, 0)) assertTrue(abs(((c shr s) and 255) - ((back shr s) and 255)) <= 5, "$c")
        }
    }

    @Test fun codes() {
        assertEquals("#F56D0B", C.code(0xF56D0B, HEX)); assertEquals("rgb(245, 109, 11)", C.code(0xF56D0B, RGB)); assertEquals("hsl(25, 92%, 50%)", C.code(0xF56D0B, HSL))
        assertEquals("#F56D0B", C.clean("f56d0b", HEX)); assertEquals("245, 109, 11", C.clean("rgb(245, 109, 11)", RGB)); assertEquals("", C.clean("#", HEX))
    }

    @Test fun incompleteIsRejected() {
        assertNull(C.parse("#F56D", HEX)); assertNull(C.parse("245, 109", RGB)); assertNull(C.parse("300, 0, 0", RGB)); assertNull(C.parse("25, 120, 50", HSL)); assertNull(C.parse("", RGB))
    }

    @Test fun pointerKeepsItsHue() {
        val c = C.Hsv(200f, .8f, .6f)
        assertEquals(c, C.follow(c, C.rgb(c)))
        assertEquals(C.Hsv(200f, .8f, 0f), C.follow(c, 0x000000)); assertEquals(C.Hsv(200f, 0f, 1f), C.follow(c, 0xFFFFFF))
        assertEquals(0f, C.follow(c, 0xFF0000).h)
    }
}
