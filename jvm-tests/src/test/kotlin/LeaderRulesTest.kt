import com.ninonime.app.data.LeaderRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LeaderRulesTest {
    @Test fun nomorPanjangMengecil() {
        assertEquals(16f, LeaderRules.rankSize("4")); assertEquals(16f, LeaderRules.rankSize("99"))
        // lebar angka tebal sekitar 0,62 dari ukuran hurufnya; kolom nomornya 28 dp
        for (t in listOf("100", "1234", "12345")) assertTrue(t.length * .62f * LeaderRules.rankSize(t) <= 28f, t)
    }

    @Test fun barisSendiri() {
        assertNull(LeaderRules.mineNote(ranked = true, loaded = true, failed = false, role = "user"))
        assertEquals("Belum ada EXP", LeaderRules.mineNote(false, loaded = true, failed = false, role = "user"))
        assertEquals("Memuat…", LeaderRules.mineNote(false, loaded = false, failed = false, role = "user"))
        assertEquals("Belum bisa dimuat", LeaderRules.mineNote(false, loaded = false, failed = true, role = "user"))
        assertEquals("Tidak ikut peringkat", LeaderRules.mineNote(false, loaded = true, failed = false, role = "developer"))
        assertEquals(50, LeaderRules.MAX)
    }
}
