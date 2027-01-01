import com.ninonime.app.data.Adaptation
import com.ninonime.app.data.AnimeNextLogic
import com.ninonime.app.data.PeopleLogic
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Bentuk jawabannya disalin dari AniList (1 Januari 2027), isinya diringkas. */
class PeopleLogicTest {
    private fun node(id: Int, title: String, format: String = "TV", adult: Boolean = false, extra: String = "") =
        """"node":{"id":$id,"type":"ANIME","format":"$format","status":"FINISHED","isAdult":$adult,"countryOfOrigin":"JP","seasonYear":2019,"startDate":{"year":2019},"episodes":12,"bannerImage":null,"coverImage":{"large":"https://s4.anilist.co/c$id.jpg"},"title":{"romaji":"$title","english":null,"native":"題"},"synonyms":[]$extra}"""
    private fun who(id: Int, name: String, image: String = "https://s4.anilist.co/$id.png") = """"id":$id,"name":{"full":"$name","native":null},"image":{"large":"$image"}"""
    private fun root(body: String) = Json.parseToJsonElement("""{"data":{"x":$body}}""") as JsonObject
    private fun text(s: String) = JsonPrimitive(s).toString()

    @Test fun karakter() {
        val desc = "__Height:__ 184 cm (6'0\")\n__Weight:__ 76 kg\n\nSahabat [Kakashi](https://anilist.co/character/85).\n\nNanti: ~!dia menikah!~\n\n~!rahasia\nbesar!~"
        val p = PeopleLogic.parse(root("""{"id":1,"name":{"full":"Guy Might","native":"マイト・ガイ","alternative":["Maito Gai",""]},"image":{"large":"https://s4.anilist.co/b1.png"},"description":${text(desc)},"gender":"Male","age":"26-31","bloodType":"B","dateOfBirth":{"year":null,"month":1,"day":1},"favourites":2399,
            "media":{"pageInfo":{"hasNextPage":false},"edges":[
              {"characterRole":"SUPPORTING","voiceActors":[{${who(9, "Skip")},"languageV2":"English"},{${who(5, "Masashi Ebara", "https://s4.anilist.co/default.jpg")},"languageV2":"Japanese"}],${node(20, "NARUTO")}},
              {"characterRole":"MAIN","voiceActors":[{${who(5, "Masashi Ebara")},"languageV2":"Japanese"}],${node(21, "Film", "MOVIE")}},
              {"characterRole":"MAIN","voiceActors":[],${node(22, "Dewasa", adult = true)}}]}}"""))!!
        assertEquals("Guy Might", p.name); assertEquals("マイト・ガイ", p.native); assertEquals("Maito Gai", p.alias); assertEquals(1 to 1, p.born)
        assertEquals(listOf("Tanggal lahir" to "1 Januari", "Umur" to "26-31 tahun", "Jenis kelamin" to "Laki-laki", "Golongan darah" to "B", "Tinggi badan" to "184 cm (6'0\")", "Berat badan" to "76 kg"), p.facts)
        assertEquals("Sahabat Kakashi.", p.about)                                               // bocoran dan judul kosongnya ikut hilang
        assertEquals(listOf("Masashi Ebara", "Skip"), p.voices.map { it.person.name }); assertEquals("", p.voices[0].person.image)
        assertEquals(listOf("Karakter pendukung", "Karakter utama"), p.shows.map { it.part }); assertEquals(listOf("TV · 2019 · 12 eps", "Film · 2019".let { p.shows[1].meta }), p.shows.map { it.meta })
        assertTrue(!p.shows[1].meta.contains("eps")); assertEquals(false, p.next)
    }

    @Test fun pengisiSuara() {
        val desc = "[Twitter](https://twitter.com/a_b) | [Wiki (jp)](https://ja.wikipedia.org/wiki/古賀(声優))\n\nAoi Koga is a voice actress.\n\n__Awards:__\n• Best Lead for [Kaguya](https://anilist.co/character/1/)\n\nNon-Anime Roles:\n~!\n• [Paimon](https://x.y/z)!~"
        val p = PeopleLogic.parse(root("""{${who(123, "Aoi Koga")},"description":${text(desc)},"gender":"Female","age":33,"bloodType":null,"homeTown":"Saga, Japan","yearsActive":[2014],"dateOfBirth":{"year":1993,"month":8,"day":24},"dateOfDeath":{"year":null,"month":null,"day":null},"favourites":4208,
            "media":{"pageInfo":{"hasNextPage":true},"edges":[
              {"characterRole":"MAIN","characters":[{${who(1, "Kaguya")}}],${node(30, "Kaguya-sama")}},
              {"characterRole":"BACKGROUND","characters":[{${who(2, "Murid")}},{${who(1, "Kaguya")}}],${node(30, "Kaguya-sama")}},
              {"characterRole":"SUPPORTING","characters":[],${node(31, "Lain")}}]}}"""))!!
        assertEquals(listOf("Tanggal lahir" to "24 Agustus 1993", "Umur" to "33 tahun", "Jenis kelamin" to "Perempuan", "Asal" to "Saga, Japan", "Tahun aktif" to "Sejak 2014"), p.facts)
        assertEquals("Aoi Koga is a voice actress.\n\nAwards:\n• Best Lead for Kaguya", p.about)
        assertEquals(2, p.shows.size); assertEquals(listOf("Kaguya", "Murid"), p.shows[0].roles.map { it.name }); assertEquals("Karakter utama", p.shows[0].part); assertEquals(true, p.next)
        assertEquals(2, PeopleLogic.merge(p.shows + p.shows).size)                              // halaman kedua memuat anime yang sama
    }

    @Test fun tidakAda() {
        assertNull(PeopleLogic.parse(Json.parseToJsonElement("""{"data":{"x":null},"errors":[{"message":"Not Found."}]}""") as JsonObject))
        assertNull(PeopleLogic.parse(JsonObject(emptyMap())))
        assertEquals("" to "1976", PeopleLogic.date(0, 0, 0) to PeopleLogic.date(1976, 0, 0)); assertEquals("", PeopleLogic.about("").second)
    }

    /** Baris OVA di daftar anime hanya membuka OVA; serial tetap tidak pernah membuka OVA. */
    @Test fun ovaHanyaUntukOva() {
        fun a(format: String) = Adaptation(1, listOf("Kota Hujan"), emptyList(), format, "FINISHED", 0)
        assertEquals(AnimeNextLogic.EXACT, AnimeNextLogic.same(a("OVA"), "Kota Hujan", type = "OVA")); assertEquals(0, AnimeNextLogic.same(a("TV"), "Kota Hujan", type = "OVA")); assertEquals(0, AnimeNextLogic.same(a("OVA"), "Kota Hujan", type = "Special"))
    }
}
