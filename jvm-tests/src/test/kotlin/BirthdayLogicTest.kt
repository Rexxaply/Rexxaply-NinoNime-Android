import com.ninonime.app.data.BirthdayLogic
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

class BirthdayLogicTest {
    private fun char(id: Int, name: String, fans: Int, shows: String, image: String = "https://s4.anilist.co/$id.png") =
        """{"id":$id,"name":{"full":"$name"},"image":{"large":"$image"},"favourites":$fans,"dateOfBirth":{"month":1,"day":1},"media":{"nodes":[$shows]}}"""
    private fun show(t: String, adult: Boolean = false) = """{"isAdult":$adult,"title":{"romaji":"$t","english":null},"synonyms":["$t Alt"]}"""
    private fun root(vararg c: String) = Json.parseToJsonElement("""{"data":{"Page":{"characters":[${c.joinToString(",")}]}}}""") as JsonObject
    private val key = { t: String -> t.lowercase() }

    @Test fun tontonanSendiriDidahulukan() {
        val all = BirthdayLogic.parse(root(char(1, "Terkenal", 9000, show("Judul Besar")), char(2, "Favoritku", 12, show("Judulku")), char(3, "Lumayan", 700, show("Judul Lain"))))
        val l = BirthdayLogic.line(all, mapOf("judulku" to 77), key)
        assertEquals(listOf("Favoritku", "Terkenal", "Lumayan"), l.map { it.char.name }); assertEquals(listOf(77, null, null), l.map { it.watched })
        assertEquals("Judulku", l[0].show); assertEquals(1 to 1, l[0].char.date)
        assertEquals(77, BirthdayLogic.line(all, mapOf("judulku alt" to 77), key)[0].watched)      // judul lain anime yang sama
    }

    @Test fun selainItuHanyaYangDikenal() {
        val all = BirthdayLogic.parse(root(char(2, "Biasa", 12, show("Judul Kecil")), *(1..20).map { char(10 + it, "K$it", 1000 + it, show("Judul $it")) }.toTypedArray()))
        val l = BirthdayLogic.line(all, emptyMap(), key)
        assertEquals(BirthdayLogic.MOST, l.size); assertEquals("K20", l[0].char.name); assertEquals(0, l.count { it.char.name == "Biasa" })
        assertEquals(emptyList(), BirthdayLogic.line(emptyList(), emptyMap(), key))
    }

    @Test fun yangTidakLayakDibuang() {
        val all = BirthdayLogic.parse(root(char(1, "Dewasa", 9000, show("X", adult = true)), char(2, "Tanpa foto", 9000, show("Y"), "https://s4.anilist.co/default.jpg"), char(3, "Tanpa anime", 9000, "")))
        assertEquals(emptyList(), all); assertEquals(emptyList(), BirthdayLogic.parse(JsonObject(emptyMap())))
    }

    /** Yang disimpan per tanggal dibaca lagi persis sama, tanpa judul beraksara lain. */
    @Test fun simpanDanBaca() {
        val raw = """{"id":7,"name":{"full":"A \"B\""},"image":{"large":"https://s4.anilist.co/7.png"},"favourites":5,"dateOfBirth":{"month":1,"day":2},"media":{"nodes":[{"title":{"romaji":"Kota","english":"City"},"synonyms":["鬼滅","Kóta 2","Ciudad"]}]}}"""
        val all = BirthdayLogic.parse(root(raw, char(2, "Lain", 9, show("X")), char(3, "Lagi", 9, show("Y"))))
        assertEquals(listOf("Kota", "City", "Kóta 2", "Ciudad"), all[0].shows[0]); assertEquals(1 to 1, BirthdayLogic.dateOf(all)); assertEquals(null, BirthdayLogic.dateOf(emptyList()))
        assertEquals(all, BirthdayLogic.decode(Json.parseToJsonElement(BirthdayLogic.encode(all)) as kotlinx.serialization.json.JsonArray))
    }
}
