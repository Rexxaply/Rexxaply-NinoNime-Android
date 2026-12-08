import com.ninonime.app.data.source.AnimeMerge
import com.ninonime.app.data.source.TitleNorm
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class TitleNormTest {
    private fun same(a: String, b: String) = assertEquals(TitleNorm.key(a), TitleNorm.key(b), "$a <> $b")
    private fun diff(a: String, b: String) = assertNotEquals(TitleNorm.key(a), TitleNorm.key(b), "$a == $b")

    @Test fun ignoresCaseSymbolsAndNoise() {
        same("Fool Night", "FOOL NIGHT Sub Indo")
        same("Nonton Boruto: Naruto Next Generations Subtitle Indonesia", "Boruto - Naruto Next Generations")
        same("Re:Zero kara Hajimeru Isekai Seikatsu", "Re Zero kara Hajimeru Isekai Seikatsu [BATCH]")
        same("Tsuki ga Michibiku Isekai Douchuu", "Tsuki ga Michibiku Isekai Douchuu (TV)")
    }

    @Test fun unifiesSeasonVariants() {
        val k = TitleNorm.key("Black Clover Season 2")
        for (v in listOf("Black Clover S2", "Black Clover 2nd Season", "Black Clover Second Season", "Black Clover Season2", "Black Clover Musim 2", "black clover season 2 sub indo"))
            assertEquals(k, TitleNorm.key(v), v)
        same("Overlord II", "Overlord Season 2")
        same("Bleach Season 1", "Bleach")
    }

    @Test fun keepsDifferentTitlesApart() {
        diff("Black Clover", "Black Clover Season 2")
        diff("Black Clover Season 2", "Black Clover Season 3")
        diff("Attack on Titan", "Attack on Titan Part 2")
        diff("Mob Psycho 100", "Mob Psycho 100 II")
        diff("Naruto", "Naruto Shippuden")
        assertEquals("", TitleNorm.key("!!! ???"))
    }

    @Test fun movieIsNotMergedWithSeries() {
        assertNotEquals(TitleNorm.dedupeKey("Kimi no Na wa", "Movie"), TitleNorm.dedupeKey("Kimi no Na wa", "TV"))
        assertEquals(TitleNorm.dedupeKey("Kimi no Na wa", "Movie"), TitleNorm.dedupeKey("Kimi no Na wa.", "movie"))
    }

    private data class A(val t: String, val ty: String = "TV", val src: String)

    @Test fun complementOnlyAddsMissingTitles() {
        val sama = listOf(A("Black Clover Season 2", src = "s"), A("Fool Night", src = "s"))
        val kuro = listOf(A("Fool Night", src = "k"), A("Black Clover S2", src = "k"), A("Overgeared", src = "k"), A("Overgeared", src = "k"), A("???", src = "k"))
        val out = AnimeMerge.merge(sama, kuro, { it.t }, { it.ty })
        assertEquals(listOf("s:Black Clover Season 2", "s:Fool Night", "k:Overgeared", "k:???"), out.map { "${it.src}:${it.t}" })
    }

    @Test fun primaryEmptyShowsComplementAndViceVersa() {
        val k = listOf(A("Overgeared", src = "k"))
        assertEquals(k, AnimeMerge.merge(emptyList(), k, { it.t }, { it.ty }))
        assertEquals(k, AnimeMerge.merge(k, emptyList(), { it.t }, { it.ty }))
    }
}
