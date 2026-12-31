import com.ninonime.app.data.SearchHints
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchHintsTest {
    @Test fun judulDiringkasSepertiYangDiketikOrang() {
        assertEquals("Black Clover", SearchHints.short("Black Clover"))
        assertEquals("Fairy Tail", SearchHints.short("Fairy Tail: 100 Years Quest"))
        assertEquals("Spy x Family", SearchHints.short("Spy x Family Season 3"))
        assertEquals("Oshi no Ko", SearchHints.short("Oshi no Ko 3rd Season Sub Indo"))
        assertEquals("Bastard", SearchHints.short("Bastard (HWANG Youngchan)"))
        assertEquals("Re:Monster", SearchHints.short("Re:Monster"))
        assertEquals("86", SearchHints.short("86"))
    }

    @Test fun yangTerlaluPanjangDilewati() {
        assertEquals("", SearchHints.short("Akuyaku Tensei shite Sekai o Sukuttara Tsuihou Sareta"))
        assertEquals("", SearchHints.short(""))
    }

    @Test fun terbaruDanPopulerSelangSelingTanpaKembar() {
        assertEquals(
            listOf("A baru", "One Piece", "B baru", "Naruto", "C baru"),
            SearchHints.titles(listOf("A baru", "B baru", "C baru", "one piece"), listOf("One Piece", "Naruto")),
        )
        assertEquals(3, SearchHints.titles((1..20).map { "Judul $it" }, emptyList(), 3).size)
        assertTrue(SearchHints.titles(emptyList(), emptyList()).isEmpty())
    }

    @Test fun potonganTidakMembelahHuruf() {
        assertEquals("", SearchHints.part("Naruto", 0)); assertEquals("Nar", SearchHints.part("Naruto", 3)); assertEquals("Naruto", SearchHints.part("Naruto", 9))
        val e = "A\uD83D\uDE00B"
        assertEquals(3, SearchHints.length(e)); assertEquals("A\uD83D\uDE00", SearchHints.part(e, 2))
    }
}
