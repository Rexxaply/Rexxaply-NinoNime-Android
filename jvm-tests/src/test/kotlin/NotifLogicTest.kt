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

class NotifPopupTest {
    private fun nk(id: Long, at: Long, read: Boolean = false, kind: String = "ninokuu") =
        Notif(id, "Judul $id", "isi", null, null, "", read, at, kind)

    @Test fun idNegatifTerdeteksiBaru_danTidakBerulang() {
        val items = listOf(nk(-5, 300), nk(-4, 200), nk(-3, 100))
        val first = NotifLogic.popupCandidates(items, seen = emptySet(), firstRun = false)
        assertEquals(listOf(-5L, -4L, -3L), first.map { it.id })                      // id negatif tidak terlewat
        val seen = NotifLogic.nextSeen(items, emptySet())
        assertTrue(NotifLogic.popupCandidates(items, seen, false).isEmpty())            // pemeriksaan berikutnya: tidak muncul lagi
        val again = NotifLogic.popupCandidates(listOf(nk(-6, 400)) + items, seen, false)
        assertEquals(listOf(-6L), again.map { it.id })                                  // hanya yang benar-benar baru
    }

    @Test fun pertamaKali_hanyaMencatat_tanpaPopup() {
        val items = listOf(nk(-2, 20), nk(-1, 10))
        assertTrue(NotifLogic.popupCandidates(items, emptySet(), firstRun = true).isEmpty())
        assertEquals(setOf(-2L, -1L), NotifLogic.nextSeen(items, emptySet()))
    }

    @Test fun hanyaNinokuuYangBelumDibaca() {
        val items = listOf(nk(-1, 10, read = true), nk(7, 20, kind = ""), nk(-2, 30, kind = "chat"), nk(-3, 40))
        assertEquals(listOf(-3L), NotifLogic.popupCandidates(items, emptySet(), false).map { it.id })
    }

    @Test fun batasTigaPopup_sisanyaTetapDianggapTerlihat() {
        val items = (1..6).map { nk(-it.toLong(), it * 10L) }
        val c = NotifLogic.popupCandidates(items, emptySet(), false)
        assertEquals(3, c.size); assertEquals(-6L, c.first().id)
        assertEquals(6, NotifLogic.nextSeen(items, emptySet()).size)                    // yang tak dimunculkan tidak muncul belakangan
    }

    @Test fun ingatanDipangkas_dan_disimpanKeTeks() {
        val many = (1..400).map { nk(-it.toLong(), it.toLong()) }
        assertEquals(NotifLogic.SEEN_MAX, NotifLogic.nextSeen(many, emptySet()).size)
        val s = setOf(-3L, 5L, -9L)
        assertEquals(s, NotifLogic.decodeSeen(NotifLogic.encodeSeen(s)))
        assertTrue(NotifLogic.decodeSeen(null).isEmpty()); assertEquals(setOf(1L), NotifLogic.decodeSeen("x,1,,y"))
    }

    @Test fun idSistem_stabil_tidakNegatif_dan_diLuarRentangBiasa() {
        assertEquals(NotifLogic.systemId(-12), NotifLogic.systemId(-12))
        assertTrue(NotifLogic.systemId(-12) > 0 && NotifLogic.systemId(-12) != NotifLogic.systemId(-13))
        assertTrue(NotifLogic.systemId(Long.MIN_VALUE + 1) > 0)
    }

    @Test fun judulPopup_awalanNinokuu_tanpaDobel() {
        assertEquals("Ninokuu · One Piece", NotifLogic.popupTitle(nk(-1, 1).copy(title = "One Piece")))
        assertEquals("Ninokuu: Rilis", NotifLogic.popupTitle(nk(-1, 1).copy(title = "Ninokuu: Rilis")))
    }
}
