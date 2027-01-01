import com.ninonime.app.data.FinishRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FinishRulesTest {
    private val eps = (1..12).toList()

    @Test fun hanyaYangSudahTamat() {
        assertTrue(FinishRules.ended(false, "Finished Airing")); assertTrue(FinishRules.ended(false, "Completed"))
        assertFalse(FinishRules.ended(true, "Currently Airing")); assertFalse(FinishRules.ended(false, "")); assertFalse(FinishRules.ended(false, "Not yet aired"))
    }

    @Test fun episodeTerakhirDanMemangDitonton() {
        assertTrue(FinishRules.due(true, 12, eps, 12)); assertTrue(FinishRules.due(true, 12, eps, 9))
        assertFalse(FinishRules.due(true, 12, eps, 1))          // langsung lompat ke episode terakhir
        assertFalse(FinishRules.due(true, 11, eps, 11)); assertFalse(FinishRules.due(false, 12, eps, 12))
        assertFalse(FinishRules.due(true, 1, listOf(1), 1))      // film
    }

    @Test fun kalimatnya() {
        assertEquals("12 episode selesai dalam 9 hari.", FinishRules.line(12, FinishRules.days(100, 108)))
        assertEquals("12 episode selesai dalam sehari.", FinishRules.line(12, FinishRules.days(100, 100)))
        assertEquals("12 episode selesai.", FinishRules.line(12, null))
        assertNull(FinishRules.days(200, 100))                   // jam HP pernah dimundurkan
    }

    @Test fun catatanPerJudul() {
        var raw = ""
        for (i in 1..5) raw = FinishRules.note(raw, i, 10L + i, max = 3)
        assertEquals("5:15,4:14,3:13", raw)
        assertEquals(14L, FinishRules.read(raw, 4)); assertNull(FinishRules.read(raw, 1))
        assertEquals("4:20,5:15,3:13", FinishRules.note(raw, 4, 20, 3))
        assertNull(FinishRules.read("", 0)); assertEquals(3L, FinishRules.read(FinishRules.note("", -42, 3), -42))
    }
}
