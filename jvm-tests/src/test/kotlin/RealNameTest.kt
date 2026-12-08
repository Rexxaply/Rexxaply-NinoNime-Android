import com.ninonime.app.data.RealName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class RealNameTest {
    @Test fun cleanTrimsAndCollapses() {
        assertEquals("Budi Santoso", RealName.clean("  Budi \t  Santoso \n"))
        assertEquals("", RealName.clean("   "))
    }

    @Test fun acceptsRealNames() {
        for (n in listOf("Budi", "Budi Santoso", "Siti Nur Aisyah", "Muhammad Al-Fatih", "Dewi O'Neil", "Ir. Soekarno", "  Reza  Pratama ", "José Müller", "李小龍 Lee"))
            assertNull(RealName.error(n), n)
    }

    @Test fun rejectsEmptyAndTooShortOrLong() {
        assertNotNull(RealName.error(""))
        assertNotNull(RealName.error("   "))
        assertNotNull(RealName.error("Bu"))
        assertNotNull(RealName.error("a".repeat(61)))
    }

    @Test fun rejectsDigitsSymbolsAndBadEdges() {
        for (n in listOf("Budi123", "budi@mail.com", "Budi_Santoso", "http://x.y", "-Budi", "Budi-", "'Budi", "Budi #1", "😀😀😀"))
            assertNotNull(RealName.error(n), n)
    }

    @Test fun rejectsRepeatedSingleLetter() {
        assertNotNull(RealName.error("aaaa"))
        assertNotNull(RealName.error("xxx xxx"))
    }
}
