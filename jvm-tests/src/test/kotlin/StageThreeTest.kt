import com.ninonime.app.data.CoverTone
import com.ninonime.app.data.ProfilePalette
import com.ninonime.app.data.ProfileThemeMath
import com.ninonime.app.data.SceneLogic
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Warna yang mengikuti sampul dan jawaban pencarian gambar. */
class StageThreeTest {
    private fun seed(c: Int) = ProfilePalette.Seed(c, c, c, false)

    @Test fun warnaSampulSelaluTerbaca() {
        for (r in 0..255 step 51) for (g in 0..255 step 51) for (b in 0..255 step 51) {
            val c = (r shl 16) or (g shl 8) or b; val t = CoverTone.of(seed(c)); val n = "%06X".format(c)
            assertTrue(ProfileThemeMath.contrast(t.button, t.onButton) >= 4.4, "$n tombol ${ProfileThemeMath.contrast(t.button, t.onButton)}")
            assertTrue(ProfileThemeMath.contrast(t.back, 0xC9D0DC) >= 9.0, "$n latar"); assertTrue(ProfileThemeMath.contrast(t.mark, t.back) >= 6.0, "$n garis"); assertTrue(ProfileThemeMath.contrast(t.card, 0xA3ACBD) >= 5.5, "$n kartu")
        }
        assertEquals(CoverTone.PLAIN, CoverTone.of(null)); assertEquals(CoverTone.PLAIN, CoverTone.of(seed(0x8A94A8)), "warna tunggu"); assertEquals(CoverTone.PLAIN, CoverTone.of(seed(0x808080)))
        val blue = CoverTone.of(seed(0x2F6FE0)); assertTrue(blue != CoverTone.PLAIN && (blue.button and 255) > (blue.button shr 16)); assertEquals(0x14100A, CoverTone.of(seed(0xF2C531)).onButton)
    }

    @Test fun jawabanCariGambar() {
        fun one(id: Int, sim: Double, ep: String = "5", adult: Boolean = false, title: String = "Kota Hujan") =
            """{"anilist":{"id":$id,"idMal":1,"title":{"native":"雨","romaji":"$title","english":null},"synonyms":["Rain City","雨の街"],"isAdult":$adult},"filename":"x.mp4","episode":$ep,"from":663.17,"to":665.42,"similarity":$sim,"video":"https://media.trace.moe/v","image":"https://media.trace.moe/i"}"""
        val l = SceneLogic.parse("""{"frameCount":1,"error":"","result":[${one(1, .71)},${one(1, .985)},${one(2, .9, "null")},${one(3, .88, "[1,2]")},${one(4, .99, adult = true)},${one(5, .40)}]}""")
        assertEquals(listOf(1, 2, 3), l.map { it.id }); assertEquals(98, l[0].sure); assertEquals("5", l[0].episode); assertEquals("11:03", l[0].at); assertEquals("", l[1].episode); assertEquals("1, 2", l[2].episode)
        assertEquals(listOf("Kota Hujan", "Rain City"), l[0].names)
        for (s in listOf("", "galat", "[]", "{}", """{"result":null}""", """{"result":[{"anilist":5}]}""")) assertEquals(emptyList(), SceneLogic.parse(s), s)
        assertNull(SceneLogic.trouble(200)); for (c in listOf(400, 402, 429, 503)) assertNotNull(SceneLogic.trouble(c))
    }
}
