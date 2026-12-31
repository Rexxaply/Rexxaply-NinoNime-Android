import com.ninonime.app.data.GachaLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GachaLogicTest {
    private val pool = listOf("a", "b", "c", "d")
    private fun all(recent: List<String>, seen: Set<String>) = (0 until 4).mapNotNull { n -> GachaLogic.pick(pool, { it }, recent, seen) { n % it } }.toSet()

    @Test fun yangBelumPernahDibukaDidahulukan() {
        assertEquals(setOf("c", "d"), all(listOf("a"), setOf("b")))
        assertEquals("semua sudah pernah: boleh lagi, asal bukan yang barusan", setOf("b", "c", "d"), all(listOf("a"), pool.toSet()))
        assertEquals("tinggal yang barusan", pool.toSet(), all(pool, emptySet()))
    }

    @Test fun kolamKosong() = assertNull(GachaLogic.pick(emptyList<String>(), { it }, emptyList(), emptySet()) { 0 })

    @Test fun namaYangLewatSelaluBerganti() {
        var now = ""
        repeat(30) { i -> val n = GachaLogic.next(pool, now) { (i * 7) % it }; assertTrue(n != now); now = n }
        assertEquals("a", GachaLogic.next(listOf("a"), "a") { 0 })
        assertEquals("", GachaLogic.next(emptyList(), "") { 0 })
    }

    @Test fun melambatMenjelangAkhir() {
        val p = (0 until GachaLogic.TURNS).map(GachaLogic::pace)
        assertEquals(p.sorted(), p); assertTrue(p.last() > p.first() * 2); assertTrue("jangan membuat bosan", p.sum() in 1_500..3_500)
    }
}
