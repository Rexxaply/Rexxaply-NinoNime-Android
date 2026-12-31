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
        val turns = (0 until 9).map { x -> GachaLogic.turns { x } }; assertEquals(9, turns.toSet().size)
        for (n in turns) {
        val p = (0 until n).map(GachaLogic::pace)
        assertEquals(p.sorted(), p); assertTrue(p.last() > p.first()); assertTrue("jangan membuat bosan", p.sum() in 1_200..4_000)
        }
    }

    @Test fun genrePalingBanyakDua() {
        var s = GachaLogic.toggle(emptyList(), "action", 2); s = GachaLogic.toggle(s, "comedy", 2); assertEquals(listOf("action", "comedy"), s)
        assertEquals("yang ketiga diabaikan", s, GachaLogic.toggle(s, "drama", 2)); assertEquals(listOf("comedy"), GachaLogic.toggle(s, "action", 2))
    }

    @Test fun halamanJauhLaluMendekat() {
        repeat(50) { seed -> val r = java.util.Random(seed.toLong()); val p = GachaLogic.pages(12) { r.nextInt(it) }; assertTrue("halaman pertama selalu dicoba", 1 in p); assertTrue(p.all { it in 1..12 } && p.size == p.toSet().size) }
        assertEquals(listOf(1), GachaLogic.pages(1) { 0 })
    }

    @Test fun genreHarusCocokSemua() {
        assertTrue(GachaLogic.matches(listOf("Action", "Comedy", "Drama"), listOf("comedy", "action"))); assertTrue(!GachaLogic.matches(listOf("Action"), listOf("action", "comedy")))
        assertTrue("genre gabungan", GachaLogic.matches(listOf("Sci-Fi & Fantasy"), listOf("Fantasy", "Science Fiction"))); assertTrue(!GachaLogic.matches(emptyList(), listOf("action")))
        assertTrue("Drama Korea tidak lolos sebagai Drama horor", !GachaLogic.matches(listOf("Korean Drama"), listOf("Horror")))
    }

    @Test fun genreGachaAnime() {
        val all = GachaLogic.watchGenres(); assertEquals(all.size, all.map { it.second.lowercase() }.toSet().size)
        assertTrue(all.none { com.ninonime.app.data.source.GenreLogic.isAdult(it.first) }); assertEquals("Demon dan Demons jadi satu", 1, all.count { it.first.startsWith("demon") })
        assertEquals(listOf(false, true), GachaLogic.watchKinds(emptyList()).map { it.first })
        assertEquals("nama genrenya mengikuti jenisnya", listOf(listOf("demons"), listOf("demon")), GachaLogic.watchKinds(listOf("demons")).map { it.second })
        assertEquals("hanya donghua", listOf(true), GachaLogic.watchKinds(listOf("wuxia", "action")).map { it.first }); assertTrue(GachaLogic.watchKinds(listOf("wuxia", "ecchi")).isEmpty())
        all.forEach { assertTrue(it.second, GachaLogic.watchKinds(listOf(it.first)).isNotEmpty()) }
    }
}
