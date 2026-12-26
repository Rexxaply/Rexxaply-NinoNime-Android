import com.ninonime.app.data.source.AnimeMerge
import com.ninonime.app.data.source.TitleNorm
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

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

    @Test fun bdAndSpecialsBdStayApartFromTv() {
        val tv = TitleNorm.key("Isekai Meikyuu de Harem wo")
        val bd = TitleNorm.key("Isekai Meikyuu de Harem wo BD")
        val specials = TitleNorm.key("Isekai Meikyuu de Harem wo Specials")
        val specialsBd = TitleNorm.key("Isekai Meikyuu de Harem wo Specials BD")
        assertEquals(4, setOf(tv, bd, specials, specialsBd).size)
        assertEquals(bd, TitleNorm.key("Isekai Meikyuu de Harem wo Blu-ray"))
        assertEquals(bd, TitleNorm.key("Isekai Meikyuu de Harem wo Bluray"))
        assertEquals(bd, TitleNorm.key("Isekai Meikyuu de Harem wo (BD) Sub Indo"))
        // tipe BD juga memisahkan judul yang teksnya sama; BD dari tipe = BD dari judul
        assertEquals(TitleNorm.dedupeKey("Frieren", "BD"), TitleNorm.dedupeKey("Frieren BD", "BD"))
        assertNotEquals(TitleNorm.dedupeKey("Frieren", "TV"), TitleNorm.dedupeKey("Frieren", "BD"))
        // judul dipotong tidak menyeberang BD <-> TV
        assertEquals(null, find(cut, "$full BD"))
    }

    @Test fun connectorOvaAndSpecialSuffixStayWithParentSeries() {
        assertEquals(TitleNorm.dedupeKey("Another BD", "BD"), TitleNorm.dedupeKey("Another BD + OVA", "BD"))
        assertEquals(TitleNorm.key("Another BD"), TitleNorm.key("Another BD + OVA"))
        assertEquals(TitleNorm.key("Frieren"), TitleNorm.key("Frieren & OVA"))
        assertEquals(TitleNorm.key("Frieren"), TitleNorm.key("Frieren + Special"))
        assertEquals(TitleNorm.key("Frieren"), TitleNorm.key("Frieren + SP"))
        assertEquals(TitleNorm.matchKey("Another BD"), TitleNorm.matchKey("Another BD + OVA"))
        // "Specials" berdiri sendiri tetap entri terpisah (uji lama: 4 kunci berbeda)
        assertNotEquals(TitleNorm.key("Isekai Meikyuu de Harem wo"), TitleNorm.key("Isekai Meikyuu de Harem wo Specials"))
    }

    @Test fun mergeCombinesAnotherBdAndAnotherBdOvaIntoOneCard() {
        val n4 = A("Another BD", "BD", "nino4")
        val n5 = A("Another BD + OVA", "BD", "alqanime")
        assertEquals(listOf("nino4:Another BD"), AnimeMerge.merge(listOf(n4), listOf(n5), { it.t }, { it.ty }).map { "${it.src}:${it.t}" })
        // TV vs BD tetap tidak digabung
        val tv = A("Another", "TV", "samehadaku")
        assertEquals(2, AnimeMerge.merge(listOf(tv), listOf(n5), { it.t }, { it.ty }).size)
    }

    @Test fun bdFilterMatchesBdTypeOrTitle() {
        assertTrue(TitleNorm.matchesType("BD", "BD", "Frieren"))
        assertTrue(TitleNorm.matchesType("BD", "TV", "Frieren BD"))
        assertTrue(TitleNorm.matchesType("BD", "TV", "Frieren Blu-ray"))
        assertTrue(TitleNorm.matchesType("BD", "TV", "Frieren Bluray"))
        assertTrue(TitleNorm.matchesType("BD", "Special", "Isekai Meikyuu de Harem wo Specials BD"))
        assertFalse(TitleNorm.matchesType("BD", "TV", "Frieren"))
        assertFalse(TitleNorm.matchesType("BD", "TV", "Kuroko no Basket"))
        assertTrue(TitleNorm.matchesType("TV", "TV", "Frieren"))
        assertFalse(TitleNorm.matchesType("TV", "BD", "Frieren BD"))
        assertTrue(TitleNorm.matchesType("", "TV", "Frieren"))
    }

    @Test fun mergeDoesNotSwallowBdIntoSeries() {
        val out = merged(listOf("Isekai Meikyuu de Harem wo"), listOf("Isekai Meikyuu de Harem wo BD", "Isekai Meikyuu de Harem wo Specials BD"))
        assertEquals(listOf("s:Isekai Meikyuu de Harem wo", "k:Isekai Meikyuu de Harem wo BD", "k:Isekai Meikyuu de Harem wo Specials BD"), out)
    }

    private val cut = "Tsuihou sareta Cheat Fuyo Majutsushi"
    private val full = "Tsuihou sareta Cheat Fuyo Majutsushi wa Kimama na Second Life wo Ouka suru."
    private fun find(t: String, vararg c: String, type: String = "TV") = TitleNorm.pick(t, type, c.toList(), { it }, { "TV" })

    @Test fun matchesCutTitle() {
        assertEquals(full, find(cut, "Overgeared", full))
        assertEquals("$full Season 2", find("$cut S2", full, "$full Season 2"))
        assertEquals(cut, find(cut, full, cut))   // yang persis didahulukan
    }

    @Test fun cutTitleNeverCrossesSeasonsOrEntries() {
        for (other in listOf("$full Season 2", "$full S2", "$full Part 2", "$full II", "$full 2", "$full Movie", "$full OVA"))
            assertEquals(null, find(cut, other), other)
        assertEquals(null, find("$cut Season 2", full))
        assertEquals(null, find("Black Clover", "Black Clover Mahou Tei no Ken"))   // hanya 2 kata
        assertEquals(null, find("Tsuihou sareta Cheat", "Tsuihou sareta Cheater wa Isekai"))   // bukan awalan kata utuh
        assertEquals(null, find(cut, full, "$cut Gaiden"))   // dua kandidat: ragu, jangan menebak
        assertEquals(null, find(cut, full, type = "Movie"))
    }

    private data class A(val t: String, val ty: String = "TV", val src: String)

    private fun merged(sama: List<String>, kuro: List<String>) =
        AnimeMerge.merge(sama.map { A(it, src = "s") }, kuro.map { A(it, src = "k") }, { it.t }, { it.ty }).map { "${it.src}:${it.t}" }

    @Test fun mergeDropsCutDuplicatesFromSearch() {
        val game = "Tsuihou sareta Tensei Juukishi wa Game"
        assertEquals(listOf("s:$cut", "s:$game"), merged(listOf(cut, game), listOf(full, "$game Chishiki de Musou suru")))
        assertEquals(listOf("s:$full"), merged(listOf(full), listOf(cut)))   // arah sebaliknya
    }

    @Test fun mergeKeepsOtherEntries() {
        assertEquals(listOf("s:$cut", "k:$full Season 2", "k:$full Part 2"), merged(listOf(cut), listOf(full, "$full Season 2", "$full Part 2")))
        assertEquals(listOf("s:$cut", "k:$full", "k:$cut Gaiden"), merged(listOf(cut), listOf(full, "$cut Gaiden")))   // ragu: tampilkan
        assertEquals(listOf("s:$cut", "s:$cut Gaiden"), merged(listOf(cut, "$cut Gaiden"), listOf("$cut Gaiden", full)))
    }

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
