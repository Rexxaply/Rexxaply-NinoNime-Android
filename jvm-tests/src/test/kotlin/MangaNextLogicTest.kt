import com.ninonime.app.data.MangaFrom
import com.ninonime.app.data.MangaNextLogic
import com.ninonime.app.data.RelatedAnime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Teks batasnya disalin dari jawaban asli MangaBaka. */
class MangaNextLogicTest {
    private val frieren = "Vol 7, Chap 60 (S1) / Vol 9, Chap 80 (S2)"
    private val titan = "Vol 8, Chap 34 (S1 + OVA 1) / Vol 12, Chap 50 (S2) / Vol 22, Chap 90 (S3P2) / Vol 34, Chap 139 (S4P3)"
    private val spy = "Vol 7, Chap 38 (S1P2) / Vol 9, Chap 59 (S2) / Vol 13, Chap 87 (S3) Skips Chap 62.5, 68-68.5, 78"
    private fun rel(kind: String, title: String, format: String = "TV") = RelatedAnime(kind, 1, title, format = format)
    private fun next(end: String, title: String, vararg r: RelatedAnime, type: String = "TV") = MangaNextLogic.next(end, listOf(title), type, r.toList())

    @Test fun `season dicocokkan dari judul`() {
        assertEquals(MangaFrom("61", false), next(frieren, "Sousou no Frieren", rel("Sequel", "Sousou no Frieren 2nd Season")))
        assertEquals(MangaFrom("81", false), next(frieren, "Sousou no Frieren 2nd Season", rel("Prequel", "Sousou no Frieren")))
        assertEquals(MangaFrom("51", false), next(titan, "Shingeki no Kyojin Season 2", rel("Prequel", "Shingeki no Kyojin")))
        assertEquals(MangaFrom("35", false), next(titan, "Shingeki no Kyojin"))
        assertEquals("46", next("Chap 45 (S1) / Chap 110 (S2)", "Ore dake Level Up na Ken")?.ch)
    }

    @Test fun `part hanya dipakai bila cocok`() {
        assertEquals("91", next(titan, "Shingeki no Kyojin Season 3 Part 2")?.ch)
        assertNull(next(titan, "Shingeki no Kyojin Season 3", rel("Sequel", "Shingeki no Kyojin Season 3 Part 2")))
        assertEquals(MangaFrom("39", false), next(spy, "Spy x Family Part 2", rel("Prequel", "Spy x Family")))
        assertNull(next(spy, "Spy x Family", rel("Sequel", "Spy x Family Part 2")))
        assertEquals(MangaFrom("88", true), next(spy, "Spy x Family Season 3"))
        // batas satu season penuh, animenya terbagi dua: bagian pertama belum sampai ke sana
        assertNull(next("Chap 40 (S1)", "Mushoku Tensei", rel("Sequel", "Mushoku Tensei Part 2")))
        assertEquals("41", next("Chap 40 (S1)", "Mushoku Tensei Part 2", rel("Prequel", "Mushoku Tensei"))?.ch)
    }

    @Test fun `ragu berarti tanpa chapter`() {
        assertNull(next(frieren, "Sousou no Frieren Season 3"))
        assertNull(next(titan, "Shingeki no Kyojin The Final Season", rel("Prequel", "Shingeki no Kyojin Season 3 Part 2")))
        assertNull(next("Vol 113, Chap 1150 (As of EP 1180)", "One Piece"))
        assertNull(next("Chap 20 (Movie)", "Judul"))
        assertNull(next(frieren, "Sousou no Frieren", type = "Movie"))
        assertNull(next("", "Judul"))
        // OVA sebelum serinya tidak menggeser season
        assertEquals("61", next(frieren, "Sousou no Frieren", rel("Prequel", "Prolog", "OVA"))?.ch)
    }

    @Test fun `chapter sebagian, desimal, dan yang dilompati`() {
        assertEquals("181", next("Vol 8, Chap 63 (S1) / Vol 16, Chap 137 (S2) / Vol 21, Chap 181 Page 14 (S3)", "Jujutsu Kaisen Season 3")?.ch)
        assertEquals("63", next("Chap 62.5 (S1)", "Judul")?.ch)
        assertEquals("13", next("Vol 2, Chap 12", "Judul")?.ch)
        assertEquals(MangaFrom("128", true), next("Vol 17, Chap 127 (S1 + The Missing Pieces) Out of order, skips Chap 14-15", "Horimiya"))
    }

    @Test fun `manga utama dari relasi AniList`() {
        fun edge(rel: String, id: Int, type: String, format: String, title: String, adult: Boolean = false) =
            """{"relationType":"$rel","node":{"id":$id,"type":"$type","format":"$format","isAdult":$adult,"title":{"romaji":"$title","english":null}}}"""
        fun root(vararg e: String) = Json.parseToJsonElement("""{"data":{"Media":{"relations":{"edges":[${e.joinToString(",")}]}}}}""") as JsonObject
        assertEquals(2, MangaNextLogic.parseManga(root(edge("SEQUEL", 1, "ANIME", "TV", "A"), edge("SOURCE", 2, "MANGA", "MANGA", "A")))?.id)
        // sumbernya novel: versi manganya yang dipakai, spin-off tidak
        assertEquals(5, MangaNextLogic.parseManga(root(edge("SOURCE", 3, "MANGA", "NOVEL", "A"), edge("SPIN_OFF", 4, "MANGA", "MANGA", "A Mini"), edge("ALTERNATIVE", 5, "MANGA", "MANGA", "A")))?.id)
        assertNull(MangaNextLogic.parseManga(root(edge("SOURCE", 6, "MANGA", "MANGA", "A", adult = true))))
        assertNull(MangaNextLogic.parseManga(root()))
        // judul entri manganya, bukan judul animenya
        val r = MangaNextLogic.parseManga(root("""{"relationType":"SOURCE","node":{"id":120236,"type":"MANGA","format":"MANGA","isAdult":false,"title":{"romaji":"Tensei Goblin Dakedo Shitsumon Aru?","english":"So What's Wrong with Getting Reborn as a Goblin?","native":"転生ゴブリンだけど質問ある？"},"synonyms":["Tengobu","転ゴブ"]}}"""))
        assertEquals(listOf("Tensei Goblin Dakedo Shitsumon Aru?", "So What's Wrong with Getting Reborn as a Goblin?"), r?.titles)
        assertEquals(listOf("転生ゴブリンだけど質問ある？", "Tengobu", "転ゴブ"), r?.more)
    }

    @Test fun `chapter benar-benar ada di sumber`() {
        assertTrue(MangaNextLogic.has(listOf("82", "81", "80"), "81", false))
        assertTrue(MangaNextLogic.has(listOf("81.1", "80"), "81", false))
        assertFalse(MangaNextLogic.has(listOf("80", "79"), "81", false))
        assertTrue(MangaNextLogic.has(listOf("300", "299"), "81", true))
    }
}
