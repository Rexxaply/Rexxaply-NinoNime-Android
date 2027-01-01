import com.ninonime.app.data.LeaderRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LeaderRulesTest {
    @Test fun nomorPanjangMengecil() {
        assertEquals(16f, LeaderRules.rankSize("4")); assertEquals(16f, LeaderRules.rankSize("99"))
        // lebar angka tebal sekitar 0,62 dari ukuran hurufnya; kolom nomornya 28 dp
        for (t in listOf("100", "1234", "12345")) assertTrue(t.length * .62f * LeaderRules.rankSize(t) <= 28f, t)
    }

    private fun line(rank: Int?, exp: Long = 100, above: Long? = null, last: Long? = null, loaded: Boolean = true, failed: Boolean = false, role: String = "user") =
        LeaderRules.mineLine(rank, exp, above, last, loaded, failed, role) { "$it" }

    @Test fun jarakKePeringkatDiAtasnya() {
        assertEquals("Kamu di puncak", line(1))
        assertEquals("50 EXP lagi untuk naik ke #4", line(5, above = 150))
        assertEquals("1 EXP lagi untuk naik ke #4", line(5, above = 100))          // EXP sama: tetap harus lewat
        assertEquals("900 EXP lagi untuk masuk 50 besar", line(101, last = 1000))
        assertEquals("Peringkatmu saat ini", line(101))
    }

    @Test fun peringkatSendiriTidakAda() {
        assertEquals("Belum ada EXP di periode ini", line(null))
        assertEquals("Memuat peringkatmu…", line(null, loaded = false))
        assertEquals("Peringkatmu belum bisa dimuat", line(null, loaded = false, failed = true))
        assertEquals("Akun developer tidak ikut peringkat", line(null, role = "developer"))
        assertEquals(50, LeaderRules.MAX)
    }

    @Test fun naikTurunDibandingPapanLama() {
        val past = mapOf("a" to 1, "b" to 5, "c" to 3)
        assertEquals(mapOf("b" to 4, "a" to -1, "c" to 0, "d" to LeaderRules.NEW), LeaderRules.moves(mapOf("b" to 1, "a" to 2, "c" to 3, "d" to 4), past))
        // belum ada papan lama: tanpa tanda, bukan semuanya "Baru"
        assertEquals(emptyMap(), LeaderRules.moves(mapOf("a" to 1), emptyMap()))
    }

    @Test fun menyebutNamaYangDikejar() {
        assertEquals("Kurang 50 EXP untuk menyalip Tegar", LeaderRules.mineLine(5, 100, 150, null, true, false, "user", "Tegar") { "$it" })
        assertEquals(.5f, LeaderRules.chase(5, 100, 200)); assertEquals(null, LeaderRules.chase(1, 100, null)); assertEquals(1f, LeaderRules.chase(3, 200, 200))
    }
}
