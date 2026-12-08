import com.ninonime.app.data.NameFallback
import kotlin.test.Test
import kotlin.test.assertEquals

class NameFallbackTest {
    @Test fun usesNameWhenFilled() {
        assertEquals("Budi Santoso", NameFallback.pick("Budi Santoso", "budi"))
        assertEquals("Budi", NameFallback.pick("  Budi  ", "budi"))
    }
    @Test fun fallsBackToUsernameWhenBlank() {
        assertEquals("budi", NameFallback.pick(null, "budi"))
        assertEquals("budi", NameFallback.pick("", "budi"))
        assertEquals("budi", NameFallback.pick("   ", "budi"))
        assertEquals("budi", NameFallback.pick("\t\n", " budi "))
    }
    @Test fun lastResortWhenBothBlank() {
        assertEquals("pengguna", NameFallback.pick(null, null))
        assertEquals("pengguna", NameFallback.pick(" ", ""))
        assertEquals("Pengguna", NameFallback.pick(null, null, "Pengguna"))
    }
}
