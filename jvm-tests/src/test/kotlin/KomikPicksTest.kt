import com.ninonime.app.data.GenreArt
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikPicks
import java.util.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Rak tambahan Beranda Ninokuu: isinya tidak dobel dengan Top 10 dan tidak kosong untuk sumber tanpa skor. */
class KomikPicksTest {
    private fun pool(n: Int, score: (Int) -> String = { "" }) = List(n) { KomikItem("s", "k$it", "Judul $it", "", "manga", score(it), "", "", listOf(listOf("Action", "Romance", "Horror")[if (it < 40) 0 else it % 3])) }

    @Test fun `paling banyak dibaca melanjutkan Top 10`() {
        val m = KomikPicks.most(pool(72))
        assertEquals(11, m.first().rank); assertEquals("k10", m.first().item.id); assertEquals(22, m.last().rank)
        assertTrue(KomikPicks.most(pool(12)).isEmpty()); assertTrue(KomikPicks.most(emptyList()).isEmpty())
    }

    @Test fun `tidak ada komik yang tampil di dua rak`() {
        val p = pool(72) { "${it % 10}" }
        val ids = p.take(KomikPicks.TOP).map { it.id } + KomikPicks.most(p).map { it.item.id } + KomikPicks.best(p).map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test fun `pilihan terbaik menurut skor`() {
        val b = KomikPicks.best(pool(60) { "${(it % 9) + 1}" })
        assertEquals(b.map(KomikPicks::score).sortedDescending(), b.map(KomikPicks::score)); assertEquals(9.0, KomikPicks.score(b.first()))
    }

    @Test fun `sumber tanpa skor memakai genre yang beragam`() {
        val b = KomikPicks.best(pool(72))
        assertEquals(12, b.size); assertEquals(3, b.take(3).map { it.genres.first() }.toSet().size)
    }

    @Test fun `skor dari bermacam tulisan`() {
        fun s(v: String) = KomikPicks.score(KomikItem("s", "a", "", "", "", v, ""))
        assertEquals(8.5, s("8,5")); assertEquals(8.5, s("85")); assertEquals(0.0, s("")); assertEquals(0.0, s("N/A")); assertEquals(0.0, s("5000"))
        assertEquals("8,5", KomikPicks.label(KomikItem("s", "a", "", "", "", "85", ""))); assertEquals("", KomikPicks.label(KomikItem("s", "a", "", "", "", "0", "")))
    }

    @Test fun `genre hari ini berganti dan hanya yang dimiliki sumbernya`() {
        val have = listOf("Action", "Romance", "Gore")
        assertEquals("Action", KomikPicks.daily(have, 0)); assertEquals("Romance", KomikPicks.daily(have, 1)); assertEquals("Action", KomikPicks.daily(have, 2))
        assertEquals(null, KomikPicks.daily(listOf("Gore"), 5)); assertTrue(KomikPicks.daily(GenreArt.COMIC, 12_345) in GenreArt.COMIC)
        val wib = TimeZone.getTimeZone("Asia/Jakarta"); val midnight = 1_798_650_000_000L          // 31 Des 2026 00:00 WIB
        assertNotEquals(KomikPicks.today(midnight - 1, wib), KomikPicks.today(midnight, wib)); assertEquals(KomikPicks.today(midnight, wib), KomikPicks.today(midnight + 86_399_999, wib))
    }
}
