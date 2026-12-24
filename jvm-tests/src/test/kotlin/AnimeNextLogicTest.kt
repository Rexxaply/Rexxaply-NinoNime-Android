import com.ninonime.app.data.Adaptation
import com.ninonime.app.data.AnimeNextLogic
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Judul, relasi, dan statusnya disalin dari jawaban asli AniList (Desember 2026). */
class AnimeNextLogicTest {
    private fun node(id: Int, format: String, status: String, date: Int, romaji: String, en: String = "", source: String = "MANGA", extra: String = "") =
        """{"id":$id,"type":"ANIME","format":${if (format.isEmpty()) "null" else "\"$format\""},"status":"$status","isAdult":false,"source":"$source","countryOfOrigin":"JP",
            "startDate":{"year":${if (date == 0) "null" else "$date"},"month":null,"day":null},"title":{"romaji":"$romaji","english":${if (en.isEmpty()) "null" else "\"$en\""},"native":null},"synonyms":[$extra]}"""
    private fun comic(id: Int, format: String, romaji: String, en: String = "", country: String = "JP", adult: Boolean = false, vararg rel: Pair<String, String>) =
        """{"id":$id,"format":"$format","isAdult":$adult,"countryOfOrigin":"$country","title":{"romaji":"$romaji","english":${if (en.isEmpty()) "null" else "\"$en\""},"native":null},"synonyms":[],
            "relations":{"edges":[${rel.joinToString(",") { """{"relationType":"${it.first}","node":${it.second}}""" }}]}}"""
    private fun root(comics: List<String>, shows: List<String> = emptyList()) =
        Json.parseToJsonElement("""{"data":{"m":{"media":[${comics.joinToString(",")}]},"a":{"media":[${shows.joinToString(",")}]}}}""") as JsonObject
    private fun ids(l: List<Adaptation>?) = l?.map { it.id }

    @Test fun `adaptation dan alternative sama-sama dipakai`() {
        val s1 = "ALTERNATIVE" to node(1, "TV", "FINISHED", 2023, "Kusuriya no Hitorigoto"); val s2 = "ALTERNATIVE" to node(2, "TV", "FINISHED", 2025, "Kusuriya no Hitorigoto 2nd Season")
        val novel = comic(20, "NOVEL", "Kusuriya no Hitorigoto", rel = arrayOf("ADAPTATION" to node(9, "TV", "FINISHED", 2023, "Kusuriya no Hitorigoto")))
        val l = AnimeNextLogic.parse(root(listOf(novel, comic(10, "MANGA", "Kusuriya no Hitorigoto", rel = arrayOf(s2, s1)))), "Kusuriya no Hitorigoto")
        assertEquals(listOf(1, 2), ids(l)); assertEquals(1, AnimeNextLogic.first(l!!)?.id)
        // relasi lain bukan adaptasinya
        assertEquals(emptyList<Int>(), ids(AnimeNextLogic.parse(root(listOf(comic(11, "MANGA", "Judul", rel = arrayOf("SIDE_STORY" to node(3, "TV", "FINISHED", 2020, "Judul Lain"))))), "Judul")))
    }

    @Test fun `entri manga kembar memilih yang punya anime`() {
        val web = comic(1, "MANGA", "One Punch Man"); val main = comic(2, "MANGA", "One Punch-Man", rel = arrayOf("ADAPTATION" to node(5, "TV", "FINISHED", 2015, "One Punch Man")))
        assertEquals(listOf(5), ids(AnimeNextLogic.parse(root(listOf(web, main)), "One Punch Man")))
    }

    @Test fun `seri tv diutamakan, ova dan pv dibuang`() {
        val l = AnimeNextLogic.parse(root(listOf(comic(1, "MANGA", "ONE PIECE", rel = arrayOf(
            "ADAPTATION" to node(2, "OVA", "FINISHED", 1998, "ONE PIECE: Taose! Kaizoku Ganzack"), "ADAPTATION" to node(3, "MOVIE", "FINISHED", 1998, "ONE PIECE Movie"), "ADAPTATION" to node(4, "ONA", "FINISHED", 0, "ONE PIECE PV"),
            "ADAPTATION" to node(5, "TV", "RELEASING", 1999, "ONE PIECE"), "ADAPTATION" to node(6, "ONA", "NOT_YET_RELEASED", 2027, "THE ONE PIECE"))))), "One Piece")!!
        assertEquals(listOf(3, 5, 6), l.map { it.id }); assertEquals(5, AnimeNextLogic.first(l)?.id)
    }

    @Test fun `belum tayang hanya diberi keterangan`() {
        val soon = AnimeNextLogic.parse(root(listOf(comic(1, "MANGA", "Eleceed", country = "KR", rel = arrayOf("ADAPTATION" to node(2, "TV", "NOT_YET_RELEASED", 2027, "Eleceed"))))), "Eleceed")!!
        assertNull(AnimeNextLogic.first(soon)); assertEquals("Anime tayang 2027", AnimeNextLogic.soon(soon))
        val days = AnimeNextLogic.parse(root(listOf(comic(1, "MANGA", "SAKAMOTO DAYS", rel = arrayOf("ADAPTATION" to node(2, "ONA", "FINISHED", 2025, "SAKAMOTO DAYS"), "ADAPTATION" to node(3, "TV", "NOT_YET_RELEASED", 2027, "SAKAMOTO DAYS 2nd Season"))))), "Sakamoto Days")!!
        assertEquals(2, AnimeNextLogic.first(days)?.id); assertNull(AnimeNextLogic.soon(days))
        assertEquals("Anime sedang disiapkan", AnimeNextLogic.soon(listOf(Adaptation(1, listOf("X"), emptyList(), "", "NOT_YET_RELEASED", 0))))
    }

    @Test fun `ejaan sumber, bagian, dan manga yang tidak terdaftar`() {
        val goblin = root(listOf(comic(120236, "MANGA", "Tensei Goblin Dakedo Shitsumon Aru?", rel = arrayOf("ADAPTATION" to node(7, "ONA", "FINISHED", 2026, "Tensei Goblin Dakedo Shitsumon Aru?")))))
        assertEquals(listOf(7), ids(AnimeNextLogic.parse(goblin, "Tensei Goblin da kedo Shitsumon aru?")))
        assertEquals(listOf("Tensei Goblin da kedo Shitsumon aru", "Tensei Goblin"), AnimeNextLogic.queries("Tensei Goblin da kedo Shitsumon aru?"))
        assertEquals(listOf("Martial Peak"), AnimeNextLogic.queries("Martial Peak Part 1"))
        val peak = AnimeNextLogic.parse(root(listOf(comic(3, "MANGA", "Wu Lian Dianfeng", "Martial Peak", "CN", rel = arrayOf("ALTERNATIVE" to node(8, "ONA", "FINISHED", 2025, "Wu Lian Dianfeng"))))), "Martial Peak Part 1")!!
        assertTrue(peak.single().china)
        // hanya animenya yang ada: season lain ikut terkumpul, anime asli tidak
        val tbate = root(emptyList(), listOf(node(12, "TV", "FINISHED", 2026, "Saikyou no Ousama, Nidome no Jinsei 2nd Season", "The Beginning After the End Season 2"), node(11, "TV", "FINISHED", 2025, "Saikyou no Ousama, Nidome no Jinsei", "The Beginning After the End")))
        assertEquals(listOf(11, 12), ids(AnimeNextLogic.parse(tbate, "The Beginning After the End")))
        assertNull(AnimeNextLogic.parse(root(emptyList(), listOf(node(13, "TV", "FINISHED", 2020, "Senja", source = "ORIGINAL"))), "Senja"))
        // satu suku kata berbeda pada judul panjang
        val knight = root(emptyList(), listOf(node(14, "TV", "FINISHED", 2026, "Tsuihou Sareta Tensei Juukishi wa Game Chishiki de Musou Suru"), node(15, "TV", "FINISHED", 2024, "Party kara Tsuihou sareta Sono Chiyushi")))
        assertEquals(listOf(14), ids(AnimeNextLogic.parse(knight, "Tsuihou Sareta Tenshou Juu Kishi wa Game Chishiki de Musou Suru")))
        assertNull(AnimeNextLogic.parse(root(listOf(comic(4, "MANGA", "Judul Lain"))), "Judul")); assertNull(AnimeNextLogic.parse(Json.parseToJsonElement("""{"data":null}""") as JsonObject, "Judul"))
        assertNull(AnimeNextLogic.parse(root(listOf(comic(5, "MANGA", "Judul", adult = true))), "Judul"))
    }

    private fun show(id: Int, title: String, en: String = "", format: String = "TV", start: Int = 20200101) = Adaptation(id, listOf(title, en).filter { it.isNotEmpty() }, emptyList(), format, "FINISHED", start)

    @Test fun `season di sumber harus sama`() {
        val s1 = show(1, "Jujutsu Kaisen"); val s2 = show(2, "Jujutsu Kaisen 2nd Season", "JUJUTSU KAISEN Season 2")
        assertEquals(AnimeNextLogic.EXACT, AnimeNextLogic.same(s1, "Jujutsu Kaisen Sub Indo")); assertEquals(0, AnimeNextLogic.same(s1, "Jujutsu Kaisen Season 2"))
        assertEquals(AnimeNextLogic.EXACT, AnimeNextLogic.same(s2, "Jujutsu Kaisen Season 2")); assertEquals(0, AnimeNextLogic.same(s2, "Jujutsu Kaisen"))
        assertEquals(0, AnimeNextLogic.same(s1, "Jujutsu Kaisen", type = "Movie")); assertEquals(0, AnimeNextLogic.same(s1, "Jujutsu Kaisen BD"))
        assertEquals(AnimeNextLogic.EXACT, AnimeNextLogic.same(show(3, "Tensei Goblin Dakedo Shitsumon Aru?"), "Tensei Goblin da kedo Shitsumon Aru?"))
        // judul panjang yang dipotong sumbernya perlu dipastikan dulu
        val mage = show(4, "Tsuihou Sareta Cheat Fuyo Majutsushi wa Kimama na Second Life wo Ouka Suru.")
        assertEquals(AnimeNextLogic.LOOSE, AnimeNextLogic.same(mage, "Tsuihou sareta Cheat Fuyo Majutsushi")); assertEquals(0, AnimeNextLogic.same(mage, "Tsuihou sareta Tensei Juukishi"))
    }

    @Test fun `riwayat terbaru menentukan season`() {
        val l = listOf(show(1, "Kimetsu no Yaiba"), show(2, "Kimetsu no Yaiba: Yuukaku-hen"), show(3, "Kimetsu no Yaiba: Katanakaji no Sato-hen"))
        assertEquals(1 to "Kimetsu no Yaiba", AnimeNextLogic.watched(l, listOf("One Piece", "Kimetsu no Yaiba")) { it }?.let { it.first.id to it.second })
        assertEquals(3, AnimeNextLogic.watched(l, listOf("Kimetsu no Yaiba: Katanakaji no Sato-hen", "Kimetsu no Yaiba")) { it }?.first?.id)
        assertNull(AnimeNextLogic.watched(l, listOf("One Piece")) { it }); assertEquals(2, show(9, "Vinland Saga Season 2").season); assertEquals(1, show(9, "Vinland Saga").season)
    }

    @Test fun `catatan di perangkat terbaca kembali`() {
        val l = listOf(Adaptation(1, listOf("A \"kutip\"", "B"), listOf("転ゴブ"), "TV", "FINISHED", 20260105, true), Adaptation(2, listOf("C"), emptyList(), "", "NOT_YET_RELEASED", 0))
        assertEquals(l, AnimeNextLogic.decode(Json.parseToJsonElement(AnimeNextLogic.encode(l)) as JsonArray))
    }
}
