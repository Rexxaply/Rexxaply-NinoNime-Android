import com.ninonime.app.data.komik.PageSpread
import org.junit.Assert.assertEquals
import org.junit.Test

class PageSpreadTest {
    @Test fun sampulSendiriLaluBerpasangan() {
        assertEquals(listOf(1..1, 2..3, 4..5), PageSpread.build(5, true))
        assertEquals(listOf(1..1, 2..3, 4..4), PageSpread.build(4, true))
        assertEquals(listOf(1..1), PageSpread.build(1, true))
        assertEquals(emptyList<IntRange>(), PageSpread.build(0, true))
    }

    @Test fun satuHalamanSepertiBiasa() = assertEquals(listOf(1..1, 2..2, 3..3), PageSpread.build(3, false, setOf(2)))

    @Test fun halamanMendatarTidakDipasangkan() {
        assertEquals(listOf(1..1, 2..2, 3..3, 4..5, 6..6), PageSpread.build(6, true, setOf(3)))
        // semua halaman tetap muncul tepat sekali, berurutan
        for (n in 1..12) for (a in 1..n) assertEquals((1..n).toList(), PageSpread.build(n, true, setOf(a)).flatten())
    }

    @Test fun halamanDitemukanLagiSaatLayarDiputar() {
        val s = PageSpread.build(9, true)
        assertEquals(0, PageSpread.at(s, 1)); assertEquals(2, PageSpread.at(s, 4)); assertEquals(2, PageSpread.at(s, 5)); assertEquals(4, PageSpread.at(s, 99))
        assertEquals("4-5", PageSpread.label(s[2])); assertEquals("1", PageSpread.label(s[0]))
    }
}
