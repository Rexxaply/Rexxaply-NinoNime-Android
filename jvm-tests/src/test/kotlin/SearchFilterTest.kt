import com.ninonime.app.data.source.SearchFilter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SearchFilterTest {
    private data class Item(val title: String, val alt: String = "", val slug: String = "")
    private fun run(q: String, vararg items: Item) =
        SearchFilter.filter(q, items.toList(), { it.title }, { listOf(it.alt, SearchFilter.slugText(it.slug)) }).map { it.title }

    @Test fun andLogicDropsTitlesWithOnlyOneWord() {
        val r = run(
            "isekai ntr",
            Item("Mushoku Tensei: Isekai Ittara Honki Dasu"),
            Item("Isekai Yakkyoku"),
            Item("Isekai NTR: Shinyuu no Onna wo Saikyou Skill de Otosu Houhou"),
            Item("Tensei Shitara Slime Datta Ken"),
        )
        assertEquals(listOf("Isekai NTR: Shinyuu no Onna wo Saikyou Skill de Otosu Houhou"), r)
    }

    @Test fun exactPhraseRanksFirst() {
        val r = run(
            "isekai ntr",
            Item("Ntr di Dunia Isekai"),                 // semua kata ada, frasa tidak utuh
            Item("Isekai NTR Side Story"),               // memuat frasa utuh
            Item("ISEKAI  NTR!"),                        // sama persis setelah normalisasi
        )
        assertEquals(listOf("ISEKAI  NTR!", "Isekai NTR Side Story", "Ntr di Dunia Isekai"), r)
    }

    @Test fun emptyWhenNothingMatches() {
        assertTrue(run("isekai ntr", Item("Mushoku Tensei Isekai Ittara Honki Dasu"), Item("One Piece")).isEmpty())
    }

    @Test fun matchesAltTitleAndSlug() {
        assertEquals(listOf("Pedang Iblis"), run("demon sword", Item("Pedang Iblis", alt = "The Demon Sword")))
        assertEquals(listOf("Judul Lain"), run("isekai ntr", Item("Judul Lain", slug = "https://kiryuu.net/manga/isekai-ntr-shinyuu/")))
    }

    @Test fun normalizesPunctuationAndCompactQuery() {
        assertEquals(listOf("Re:Zero kara Hajimeru Isekai Seikatsu"), run("re zero", Item("Re:Zero kara Hajimeru Isekai Seikatsu"), Item("Zero no Tsukaima")))
        assertEquals(listOf("Re:Zero kara Hajimeru Isekai Seikatsu"), run("rezero", Item("Re:Zero kara Hajimeru Isekai Seikatsu")))
    }

    @Test fun wordPrefixNotSubstring() {
        assertEquals(listOf("Isekai NTR"), run("isek ntr", Item("Isekai NTR"), Item("Isekai Entrance")))
        assertTrue(run("ntr", Item("Entrance Exam")).isEmpty())
    }

    @Test fun shortWordsMustMatchWhole() {
        assertEquals(listOf("Ore no Imouto"), run("ore no", Item("Orenji Nobita"), Item("Ore no Imouto"), Item("Ore wa Norowareta")).take(1))
        assertTrue(run("ore no", Item("Orenji Nobita")).isEmpty())
        assertTrue(run("solo leveling 2", Item("Solo Leveling 20")).isEmpty())
        assertTrue(run("hero", Item("The Road")).isEmpty())
        assertEquals(listOf("Solo Leveling"), run("solo lev", Item("Solo Leveling"), Item("Solo Max")))
    }

    @Test fun blankQueryKeepsEverything() {
        assertEquals(listOf("A", "B"), run("  ?! ", Item("A"), Item("B")))
    }
}
