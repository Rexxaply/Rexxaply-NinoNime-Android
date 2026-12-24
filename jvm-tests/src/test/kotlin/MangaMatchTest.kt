import com.ninonime.app.data.MangaAsk
import com.ninonime.app.data.MangaMatch
import com.ninonime.app.data.MangaRel
import org.junit.Assert.assertEquals
import org.junit.Test

/** Judul kiri dari entri manga AniList, judul kanan persis seperti tertulis di BacaKomik, Komiku, dan Kiryuu. */
class MangaMatchTest {
    private val goblin = MangaRel(120236, listOf("Tensei Goblin Dakedo Shitsumon Aru?", "So What's Wrong with Getting Reborn as a Goblin?"), more = listOf("転生ゴブリンだけど質問ある？", "Tengobu", "転ゴブ"))
    private val mage = "Tsuihou Sareta Cheat Fuyo Majutsushi wa Kimama na Second Life wo Ouka Suru.: Ore wa Buki dake ja Naku, Arayuru Mono ni \"Kyouka Point\" wo Fuyo Dekiru shi"
    private fun grade(want: String, title: String, alt: String = "") = MangaMatch(MangaRel(1, listOf(want))).grade(title, alt)

    @Test fun `spasi, tanda baca, dan ejaan partikel diabaikan`() {
        assertEquals(MangaMatch.EXACT, MangaMatch(goblin).grade("Tensei Goblin da kedo Shitsumon aru?"))
        assertEquals(MangaMatch.EXACT, grade("Kimi ga Shinu made Koi wo Shitai", "Kimi ga Shinu Made Koi o Shitai"))
        assertEquals(MangaMatch.EXACT, grade("Kyouran Reijou Nia Liston: Byoujaku Reijou ni Tensei", "Kyouran Reijou Nia Liston – Byoujaku Reijou ni Tensei"))
        assertEquals(MangaMatch.EXACT, grade("Jujutsu Kaisen", "Jujutsu Kaisen")); assertEquals(MangaMatch.EXACT, grade("Youjo Senki", "Yōjo Senki"))
        assertEquals(MangaMatch.EXACT, grade("SPY×FAMILY", "Spy x Family")); assertEquals(MangaMatch.EXACT, grade("A Returner's Magic Should Be Special", "A Returner’s Magic Should Be Special"))
    }

    @Test fun `judul Inggris, judul asli, dan sinonim ikut dicocokkan`() {
        assertEquals(MangaMatch.EXACT, MangaMatch(goblin).grade("Goblin", "Apa saja, So What's Wrong With Getting Reborn as a Goblin?"))
        assertEquals(MangaMatch.EXACT, MangaMatch(goblin).grade("Goblin", "転生ゴブリンだけど質問ある?"))
        assertEquals(0, MangaMatch(goblin).grade("Tengobu"))
    }

    @Test fun `subjudul terpotong dan selisih satu suku kata`() {
        assertEquals(MangaMatch.CUT, grade(mage, "Tsuihou Sareta Cheat Fuyo Majutsushi wa Kimama na Second Life o Ouka Suru"))
        assertEquals(MangaMatch.CUT, grade(mage, "Tsuihou Sareta Cheat Fuyo Majutsushi wa Kimama na Second Life o Ouka Suru.: Ore wa Buki dake ja Naku"))
        assertEquals(MangaMatch.CUT, grade("Mezametara Saikyou Soubi to Uchuusen-mochi datta node, Ikkodate Mezashite Youhei to shite Jiyuu ni Ikitai", "Mezametara Saikyou Soubi to Uchuusen-mochi datta no de"))
        assertEquals(MangaMatch.NEAR, grade("Tsuihou Sareta Tensei Juukishi wa Game Chishiki de Musou Suru", "Tsuihou Sareta Tenshou Juu Kishi wa Game Chishiki de Musou Suru"))
        assertEquals(MangaMatch.NEAR, grade("Toumei na Yoru ni Kakeru Kimi to, Me ni Mienai Koi wo Shita.", "Toumei na Yoru ni Kakeru-kun to, Me ni Mienai Koi wo Shita."))
    }

    @Test fun `judul lain tetap ditolak`() {
        for (t in listOf("Goblin Reijou to Tensei Kizoku ga Shiawase ni Naru Made", "Tensei Shitara SSS-Kyuu Goblin ni Narimashita", "Suterareta Tensei Kenja", "Tensei Goblin")) assertEquals(t, 0, MangaMatch(goblin).grade(t))
        assertEquals(0, grade("Sousou no Frieren", "Sousou no Frieren Anthology")); assertEquals(0, grade("Sousou no Frieren", "Frieren"))
        assertEquals(0, grade("Boruto: Two Blue Vortex", "Boruto")); assertEquals(0, grade("Mushoku Tensei: Isekai Ittara Honki Dasu", "Mushoku Tensei"))
        val danmachi = "Dungeon ni Deai wo Motomeru no wa Machigatteiru Darou ka"
        assertEquals(0, grade("$danmachi Gaiden: Sword Oratoria", danmachi)); assertEquals(0, grade(danmachi, "$danmachi II")); assertEquals(0, grade("$danmachi 2", "$danmachi 3"))
    }

    @Test fun `kata kunci dari yang longgar sampai lengkap`() {
        val w = MangaMatch.words(goblin.titles)
        assertEquals("Tensei Goblin", w.short); assertEquals("Tensei Goblin Dakedo", w.mid); assertEquals("Tensei Goblin Dakedo Shitsumon Aru", w.long); assertEquals("So What's Wrong", w.other); assertEquals("So What Wrong", MangaMatch.plain(w.other))
        fun short(t: String) = MangaMatch.words(listOf(t)).short
        assertEquals("Kimi ga Shinu", short("Kimi ga Shinu made Koi wo Shitai")); assertEquals("Hotaru no Yomeiri", short("Hotaru no Yomeiri"))
        assertEquals("Clevatess", short("Clevatess: Majuu no Ou to Akago")); assertEquals("BLEACH", short("BLEACH")); assertEquals("Re Zero", short("Re:Zero kara Hajimeru"))
        assertEquals(listOf("BLEACH"), MangaMatch.words(listOf("BLEACH", "Bleach")).all)
        assertEquals("A Returner’s Magic Should", MangaMatch.words(listOf("Gwihwanjaui Mabeobeun", "“A Returner’s Magic” Should Be Special!")).other)
        assertEquals("Tsuihou Sareta Cheat Fuyo Majutsushi", MangaMatch.words(listOf(mage)).long)
    }

    @Test fun `sumber sekarang diganti hanya bila sumber lain yang punya hasil`() {
        assertEquals("westmanga", MangaAsk(listOf("a"), emptyList()).source("westmanga"))
        assertEquals("westmanga", MangaAsk(listOf("a"), listOf("komiku", "westmanga")).source("westmanga"))
        assertEquals("bacakomik", MangaAsk(listOf("a"), listOf("bacakomik", "komiku")).source("westmanga"))
    }
}
