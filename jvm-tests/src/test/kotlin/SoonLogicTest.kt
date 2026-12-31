import com.ninonime.app.data.AnimeExtrasLogic
import com.ninonime.app.data.SoonAnime
import com.ninonime.app.data.SoonLogic
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SoonLogicTest {
    private fun at(s: String) = LocalDateTime.parse(s).toInstant(SoonLogic.WIB).toEpochMilli()
    private val now = at("2026-12-31T10:00")
    private fun obj(s: String) = Json.parseToJsonElement(s) as JsonObject
    private fun day(y: Int, m: Int, d: Int, id: Int = 1, fans: Int = 0) = SoonAnime(id, "Judul", y = y, m = m, d = d, fans = fans)

    private val anilist = """{"data":{"near":{"media":[
        {"idMal":61006,"isAdult":false,"title":{"romaji":"Bocchi the Rock! 2nd Season","english":"BOCCHI THE ROCK! Season 2","native":"ぼっち・ざ・ろっく！2期"},"synonyms":["BTR 2"],"coverImage":{"extraLarge":"https://s4.anilist.co/a.jpg","large":null},
         "format":"TV","episodes":12,"duration":24,"genres":["Comedy","Music"],"source":"FOUR_KOMA_MANGA","season":"WINTER","seasonYear":2027,"startDate":{"year":2027,"month":1,"day":9},
         "description":"Baris <i>satu</i>.<br><br>\n(Source: MAL)","trailer":{"id":"2z5nOlwq9XU","site":"youtube"},"studios":{"nodes":[{"name":"CloverWorks"}]},"popularity":9,"nextAiringEpisode":{"airingAt":${at("2027-01-09T22:30") / 1000},"episode":1}},
        {"idMal":null,"title":{"romaji":"Tanpa MAL"}},{"idMal":7,"isAdult":true,"title":{"romaji":"Dewasa"}},{"idMal":8,"genres":["Hentai"],"title":{"romaji":"Dewasa 2"}},
        {"idMal":9,"title":{"romaji":null,"english":"Only English"},"trailer":{"id":"x\"><script>","site":"youtube"},"startDate":{"year":2027,"month":null,"day":null},"coverImage":{"extraLarge":"http://tak.aman/a.jpg"}}]},
        "loved":{"media":[{"idMal":61006,"title":{"romaji":"Bocchi the Rock! 2nd Season"}},{"idMal":10,"title":{"romaji":"TBA"},"trailer":{"id":"2z5nOlwq9XU","site":"dailymotion"}}]}}}"""

    @Test fun `AniList terbaca lengkap, yang 18+ dan tanpa nomor MAL dibuang`() {
        val l = SoonLogic.parseAniList(obj(anilist)); assertEquals(listOf(61006, 9, 10), l.map { it.id })
        val b = l[0]
        assertEquals("ぼっち・ざ・ろっく！2期", b.native); assertEquals("Manga 4 panel", b.source); assertEquals("Musim Dingin 2027", b.season); assertEquals("Baris satu.", b.synopsis); assertEquals("2z5nOlwq9XU", b.trailer)
        assertEquals(listOf("CloverWorks"), b.studios); assertEquals("TV" to 12, b.format to b.eps); assertEquals("09 Jan 2027 · 22:30 WIB", SoonLogic.dateText(b))
        assertEquals("Only English", l[1].title); assertEquals("", l[1].trailer); assertEquals("", l[1].cover); assertEquals("2027", SoonLogic.dateText(l[1]))
        assertEquals("", l[2].trailer); assertEquals("Belum diumumkan", SoonLogic.dateText(l[2]))
        assertTrue(SoonLogic.parseAniList(obj("""{"data":null,"errors":[{}]}""")).isEmpty())
    }

    /** Potongan jawaban asli api.tenrai.org/v1/seasons/upcoming (31 Des 2026). */
    private val tenrai = """{"pagination":{"has_next_page":true},"data":[
        {"mal_id":59068,"images":{"jpg":{"large_image_url":"https://cdn.myanimelist.net/images/anime/1830/158890l.jpg"},"webp":{"large_image_url":"https://cdn.myanimelist.net/images/anime/1830/158890l.webp"}},"trailer":{"youtube_id":"qRrXciq7-88"},
         "title":"Dungeon Meshi Season 2","title_english":"Delicious in Dungeon Season 2","title_japanese":"ダンジョン飯 Season2","title_synonyms":["Dungeon Food"],"type":"TV","source":"Manga","episodes":null,"status":"Not yet aired",
         "aired":{"from":"2027-10","to":null,"prop":{"from":{"day":null,"month":10,"year":2027}},"string":"Oct 2027 to ?"},"duration":"Unknown","rating":"R - 17+ (violence & profanity)","members":130622,"synopsis":"Second season of Dungeon Meshi.",
         "season":"fall","year":2027,"studios":[{"name":"Trigger"}],"genres":[{"name":"Adventure"}],"explicit_genres":[],"themes":[],"demographics":[{"name":"Seinen"}]},
        {"mal_id":61006,"images":{},"trailer":{"youtube_id":null},"title":"Bocchi the Rock! 2nd Season","title_english":null,"title_japanese":null,"type":"TV","source":"4-koma manga","aired":{"from":null,"prop":{"from":{"day":null,"month":null,"year":null}},"string":null},"season":null,"year":null},
        {"mal_id":3,"title":"Dewasa","rating":"Rx - Hentai"}]}"""

    @Test fun `Tenrai terbaca, tanggal yang belum pasti tidak dianggap pasti`() {
        val l = SoonLogic.parseTenrai(obj(tenrai)); assertEquals(listOf(59068, 61006), l.map { it.id }); val d = l[0]
        assertEquals("Okt 2027", SoonLogic.dateText(d)); assertNull(SoonLogic.day(d)); assertEquals("Musim Gugur 2027", d.season); assertEquals("Manga", d.source); assertEquals("qRrXciq7-88", d.trailer); assertEquals(listOf("Adventure", "Seinen"), d.genres)
        assertEquals("Belum diumumkan", SoonLogic.dateText(l[1])); assertEquals("Manga 4 panel", l[1].source); assertEquals("", l[1].trailer); assertFalse(SoonLogic.due(l[1], now))
    }

    @Test fun `simpanan di HP kembali persis`() {
        val l = SoonLogic.parseAniList(obj(anilist)) + SoonLogic.parseTenrai(obj(tenrai))
        assertEquals(l, (Json.parseToJsonElement(SoonLogic.encode(l)) as JsonArray).mapNotNull { SoonLogic.fromJson(it as JsonObject) })
        assertNull(SoonLogic.fromJson(obj("{}")))
    }

    @Test fun `hitung mundur dan status`() {
        fun c(s: SoonAnime) = SoonLogic.countdown(s, now)
        assertEquals("Hari ini", c(day(2026, 12, 31))); assertEquals("Besok", c(day(2027, 1, 1))); assertEquals("9 hari lagi", c(day(2027, 1, 9))); assertEquals("3 bulan lagi", c(day(2027, 4, 4))); assertEquals("", c(day(2027, 1, 0))); assertEquals("Menunggu rilis", c(day(2026, 12, 30)))
        // jam tayang diketahui: hari ini tapi belum jamnya = belum tiba
        val tonight = day(2026, 12, 31).copy(airAt = at("2026-12-31T22:00")); assertFalse(SoonLogic.due(tonight, now)); assertTrue(SoonLogic.due(tonight, at("2026-12-31T22:00"))); assertEquals("Hari ini", c(tonight))
        assertTrue(SoonLogic.due(day(2026, 12, 31), now)); assertFalse(SoonLogic.due(day(2027, 1, 1), now))
        // hanya bulan: baru lewat setelah bulannya habis
        assertFalse(SoonLogic.due(day(2026, 12, 0), now)); assertTrue(SoonLogic.due(day(2026, 11, 0), now)); assertFalse(SoonLogic.due(day(0, 0, 0), now))
        assertEquals("1 Jan", SoonLogic.shortDate(day(2027, 1, 1), now)); assertEquals("9 Okt 2027", SoonLogic.shortDate(day(2027, 10, 9), now)); assertEquals("Okt 2027", SoonLogic.shortDate(day(2027, 10, 0), now)); assertEquals("Segera", SoonLogic.shortDate(day(0, 0, 0), now))
        assertNull(SoonLogic.day(day(2027, 2, 30)))
    }

    @Test fun `pengingat berbunyi di jam wajar`() {
        fun r(s: SoonAnime) = SoonLogic.remindAt(s, now)
        assertEquals(at("2027-01-05T09:00"), r(day(2027, 1, 5))); assertNull(r(day(2027, 1, 0))); assertNull(r(day(2026, 12, 31))); assertNull(r(day(2026, 1, 1)))
        for ((air, want) in listOf("2027-01-05T19:30" to "2027-01-05T19:30", "2027-01-05T00:30" to "2027-01-05T08:00", "2027-01-05T22:30" to "2027-01-06T08:00", "2027-01-05T22:00" to "2027-01-05T22:00"))
            assertEquals(at(want), r(day(2027, 1, 5).copy(airAt = at(air))), air)
    }

    @Test fun `urutan - terdekat dulu, tak bertanggal menurut penggemar, tertunda di belakang`() {
        val l = listOf(day(0, 0, 0, 1, 50), day(2027, 4, 1, 2), day(2027, 1, 0, 3), day(2027, 1, 5, 4), day(2026, 8, 1, 5, 999), day(0, 0, 0, 6, 90), day(2026, 12, 20, 7), day(2027, 4, 1, 2))
        assertEquals(listOf(7, 4, 3, 2, 6, 1, 5), SoonLogic.order(l, now).map { it.id })
    }

    @Test fun `versi lama berjudul sama tidak tertukar`() {
        val s = day(2026, 12, 24)
        fun ok(year: Int?, eps: Int, x: SoonAnime = s) = SoonLogic.plausible(x, year, eps, now)
        assertTrue(ok(2026, 1)); assertTrue(ok(null, 2)); assertTrue(ok(2027, 12)); assertFalse(ok(2026, 0)); assertFalse(ok(1989, 1)); assertFalse(ok(2006, 24)); assertFalse(ok(null, 24)); assertFalse(ok(2026, 40))
        // belum tayang: hanya penayangan awal yang tahunnya jelas
        val next = day(2027, 1, 20); assertTrue(ok(2027, 1, next)); assertFalse(ok(null, 1, next)); assertFalse(ok(2026, 12, next)); assertFalse(ok(2015, 2, next))
        // sudah lama lewat: episodenya boleh sebanyak minggunya
        assertTrue(ok(2026, 24, day(2026, 6, 1)))
    }

    @Test fun `judul yang dicari - romaji dulu, tanpa yang kembar`() {
        assertEquals(listOf("Sakamoto Days", "SAKAMOTO DAYS The Animation", "サカモトデイズ"), SoonLogic.wants(SoonAnime(1, "Sakamoto Days", "SAKAMOTO DAYS The Animation", "サカモトデイズ", listOf("sakamoto days!", "!!"))))
    }

    @Test fun `musim kedua tidak pernah cocok dengan musim pertama`() {
        val s = SoonAnime(1, "Dungeon Meshi Season 2", "Delicious in Dungeon Season 2", "ダンジョン飯 Season2", listOf("Dungeon Food", "Dungeon Meshi 2nd Season")); val w = SoonLogic.wants(s)
        assertFalse("Dungeon Food" in w)
        fun pick(vararg t: String) = AnimeExtrasLogic.bestTitleMatch(w, t.map { listOf(it, "") })
        assertNull(pick("Dungeon Meshi", "Dungeon Food", "Dungeon Meshi Season 3")); assertEquals(1, pick("Dungeon Meshi", "Dungeon Meshi S2 Sub Indo")); assertEquals(0, pick("Delicious in Dungeon 2nd Season"))
    }

    @Test fun `sinopsis bersih`() {
        assertEquals("A & B\nC", SoonLogic.plain("<b>A</b> &amp; B<br />\n\nC [Written by MAL Rewrite]")); assertEquals("x", SoonLogic.plain("x ~!rahasia!~")); assertEquals("1 < 2", SoonLogic.plain("1 &lt; 2"))
    }
    @Test fun `hari ini dihitung WIB`() { assertEquals(LocalDate.of(2027, 1, 1), SoonLogic.today(at("2027-01-01T00:10"))) }
}
