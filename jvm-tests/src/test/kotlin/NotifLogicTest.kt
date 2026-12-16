import com.ninonime.app.data.Notif
import com.ninonime.app.data.NotifLogic
import com.ninonime.app.data.NotifTap
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotifLogicTest {
    private fun o(s: String) = Json.parseToJsonElement(s) as JsonObject

    @Test fun ninokuu_chapterBaru_terbaca() {
        val n = NotifLogic.parse(o("""{"id":-12,"title":"One Piece","body":"Chapter 1100 sudah rilis","cover":"https://x/c.jpg","kind":"ninokuu","source":"komiku","comic_id":"one-piece","chapter":"1100","link":"#/detail/komiku/one-piece","read":false,"created_at":"2026-12-16T10:00:00+00:00"}"""))!!
        assertEquals(-12L, n.id); assertTrue(n.fromNinokuu); assertEquals("1100", n.chapter); assertEquals("one-piece", n.comicId); assertFalse(n.read)
        assertEquals(NotifTap.NINOKUU, NotifLogic.tap(n)); assertNotNull(n.at)
    }

    @Test fun ninokuu_hanyaSourceTanpaKind_tetapDikenali() {
        val n = NotifLogic.parse(o("""{"id":-1,"title":"Balasan","body":"Seseorang membalas","source":"Ninokuu"}"""))!!
        assertEquals("ninokuu", n.kind); assertTrue(n.fromNinokuu); assertEquals(NotifTap.NINOKUU, NotifLogic.tap(n))
    }

    @Test fun ninokuu_tidakPernahMembukaInfoAnime_walauAdaAnimeId() {
        val n = NotifLogic.parse(o("""{"id":-3,"title":"X","body":"","kind":"ninokuu","anime_id":99}"""))!!
        assertEquals(NotifTap.NINOKUU, NotifLogic.tap(n))
    }

    @Test fun fieldJanggal_tidakCrash() {
        val n = NotifLogic.parse(o("""{"id":"77","title":null,"body":123,"anime_id":"abc","episode":null,"cover":"http://tak-aman/x.jpg","read":"true","created_at":"bukan tanggal","kind":null,"ref_id":"9","tambahan":{"a":[1,2]}}"""))!!
        assertEquals(77L, n.id); assertEquals("Notifikasi", n.title); assertEquals("123", n.body); assertNull(n.animeId)
        assertEquals("", n.cover); assertTrue(n.read); assertNull(n.at); assertEquals(9L, n.refId); assertEquals(NotifTap.NONE, NotifLogic.tap(n))
    }

    @Test fun judulKosongNinokuu_diberiNamaAman() {
        assertEquals("Ninokuu", NotifLogic.parse(o("""{"id":-5,"kind":"ninokuu"}"""))!!.title)
    }

    @Test fun jenisNinoNimeTetapSeperti_semula() {
        assertEquals(NotifTap.CHAT, NotifLogic.tap(NotifLogic.parse(o("""{"id":1,"title":"a","kind":"chat","ref_id":5}"""))!!))
        assertEquals(NotifTap.ANIME, NotifLogic.tap(NotifLogic.parse(o("""{"id":2,"title":"Anime","anime_id":21,"episode":3,"created_at":"2026-12-16T10:00:00Z"}"""))!!))
        assertEquals(NotifTap.NONE, NotifLogic.tap(NotifLogic.parse(o("""{"id":3,"title":"Top up","kind":"topup"}"""))!!))
        assertFalse(NotifLogic.parse(o("""{"id":2,"title":"Anime","anime_id":21}"""))!!.fromNinokuu)
    }

    @Test fun teksPanjangDipotong_dan_bukanObjek_null() {
        val n = NotifLogic.parse(o("""{"id":1,"title":"${"t".repeat(500)}","body":"${"b".repeat(900)}","chapter":"${"9".repeat(80)}"}"""))!!
        assertEquals(200, n.title.length); assertEquals(500, n.body.length); assertEquals(40, n.chapter.length)
        assertNull(NotifLogic.parse(null))
    }

    @Test fun petunjukKetuk() {
        val n = Notif(-1, "x", "", null, null, "", false, null, "ninokuu", chapter = "12")
        assertTrue(NotifLogic.ninokuuHint(n, false).contains("chapter 12"))
        assertTrue(NotifLogic.ninokuuHint(n, true).contains("Mode Baca"))
        assertTrue(NotifLogic.ninokuuHint(n.copy(chapter = ""), false).contains("kabar"))
    }
}
