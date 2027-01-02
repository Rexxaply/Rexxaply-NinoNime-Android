import com.ninonime.app.data.RadioInfo
import com.ninonime.app.data.RadioLogic
import com.ninonime.app.data.RadioSong
import com.ninonime.app.data.RadioStation
import com.ninonime.app.data.ThemeKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class RadioTest {
    private fun obj(s: String) = Json.parseToJsonElement(s).jsonObject
    private fun song(id: Int, ani: Int = id, fame: Int = -1, tv: Boolean = true) = RadioSong(id, ThemeKind.OP, 1, "Lagu $id", "", "Anime $ani", "", 2019, "https://a.animethemes.moe/$id.ogg", "", ani, tv, fame)

    // bentuk jawaban nyata themeShuffle, 2 Januari 2027
    private fun theme(type: String, seq: String, title: String, staff: String, entries: String) = """{"id":8955,"type":"$type","sequence":$seq,"song":{"title":$title,"staff":[$staff]},
      "anime":{"year":2019,"format":"TV","title":{"romaji":"Ensemble Stars!","english":null},"imagesV2":[{"facet":"SMALL_COVER","link":"https://x/s.avif"},{"facet":"LARGE_COVER","link":"https://x/l.png"}],
      "resourcesV2":[{"site":"MAL","externalId":32212},{"site":"ANILIST","externalId":21512},{"site":"X","externalId":null}]},"entries":[$entries]}"""
    private fun entry(link: String, nsfw: Boolean = false, spoiler: Boolean = false) = """{"nsfw":$nsfw,"spoiler":$spoiler,"videos":{"nodes":[{"audio":{"link":"$link"}}]}}"""
    private fun shuffle(vararg t: String) = RadioLogic.shuffled(obj("""{"data":{"themeShuffle":[${t.joinToString(",")}]}}"""))

    @Test fun jawabanAsliTerbaca() {
        val s = shuffle(theme("OP", "4", """{"romaji":"Kiseki","native":null}""", """{"role":"Performance","alias":null,"artist":{"name":{"main":"Trickstar"}}},{"role":"Composer","alias":null,"artist":{"name":{"main":"Orang Lain"}}}""", entry("https://a.animethemes.moe/EnsembleStars-OP4.ogg")))!!.single()
        assertEquals("Opening 4", s.use); assertEquals("Ensemble Stars! · 2019", s.from); assertEquals("Trickstar", s.artist)
        assertEquals(21512, s.ani); assertEquals("https://x/l.png", s.cover); assertTrue(s.tv)
    }

    @Test fun yangTidakPantasDilewati() {
        val ok = """{"romaji":"A","native":null}"""
        assertEquals(0, shuffle(theme("IN", "1", ok, "", entry("https://a/1.ogg")))!!.size)
        assertEquals(0, shuffle(theme("OP", "1", ok, "", entry("https://a/1.ogg", nsfw = true) + "," + entry("https://a/2.ogg", spoiler = true)))!!.size)
        assertEquals("https://a/3.ogg", shuffle(theme("ED", "null", ok, "", entry("https://a/1.ogg", nsfw = true) + "," + entry("https://a/3.ogg")))!!.single().audio)
        assertEquals(0, shuffle(theme("OP", "1", ok, "", entry("http://a/1.ogg")))!!.size)
        assertEquals("空", shuffle(theme("OP", "1", """{"romaji":null,"native":"空"}""", "", entry("https://a/1.ogg")))!!.single().title)
    }

    @Test fun jawabanRusakBukanKosong() {
        assertNull(RadioLogic.shuffled(obj("""{"data":null,"errors":[{"message":"Unknown field"}]}""")))
        assertNull(RadioLogic.ofAnime(obj("""{"data":{}}""")))
        assertEquals(0, RadioLogic.ofAnime(obj("""{"data":{"filterAnimeByExternalSite":[]}}"""))!!.size)
    }

    @Test fun dewasaDibuang() {
        val l = listOf(song(1), song(2), song(3))
        val info = mapOf(1 to RadioInfo("https://c/1", 50_000, false), 2 to RadioInfo("", 90_000, true))
        val k = RadioLogic.known(l, info); assertEquals(listOf(1), k.map { it.id }); assertEquals("https://c/1", k[0].cover); assertEquals(50_000, k[0].fame)
        assertEquals(listOf(1), RadioLogic.known(listOf(song(1), song(2, tv = false)), null).map { it.id })
    }

    @Test fun yangDikenalDulu_satuPerAnime_tidakBerulang() {
        val many = (1..8).map { song(it, fame = 30_000) } + song(20, ani = 1, fame = 30_000) + song(21, fame = 10)
        val c = RadioLogic.choose(many, setOf(3)); assertEquals(listOf(1, 2, 4, 5, 6, 7, 8), c.map { it.id })
        val few = listOf(song(1, fame = 30_000), song(2, fame = 5), song(3, fame = 900), song(4, fame = 100))
        assertEquals(listOf(1, 3, 4, 2), RadioLogic.choose(few, emptySet()).map { it.id })
    }

    @Test fun untukmu_palingBanyakDuaPerAnime() {
        val l = (1..6).map { song(it, ani = 1) } + (11..16).map { song(it, ani = 2) }
        repeat(20) { val m = RadioLogic.mixMine(l, emptySet()); assertEquals(4, m.size); assertNotEquals(m[0].ani, m[1].ani) }
    }

    @Test fun stasiunDanSuka() {
        assertEquals("""{"spoiler":false,"type":["OP"]}""", RadioLogic.input(RadioStation.OPENING).toString())
        assertEquals("""{"spoiler":false,"yearGte":2010,"yearLte":2019}""", RadioLogic.input(RadioStation.Y2010).toString())
        val a = song(5).copy(kind = ThemeKind.ED, artist = "B", alt = "C", cover = "https://c")
        assertEquals(listOf(a), RadioLogic.load(Json.parseToJsonElement(RadioLogic.save(listOf(a))))); assertEquals(0, RadioLogic.load(null).size)
    }
}
