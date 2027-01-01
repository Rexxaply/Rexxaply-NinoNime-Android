import com.ninonime.app.data.EnterFx
import com.ninonime.app.data.EntranceGate
import com.ninonime.app.data.FlashbackLogic
import com.ninonime.app.data.PresenceBook
import com.ninonime.app.data.WatchRow
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FlashbackTest {
    private val today = LocalDate.of(2027, 1, 5)
    private fun row(d: String, id: Int, ep: Int, min: Int = 24, genres: String = "Action", title: String = "Anime $id") = WatchRow(LocalDate.parse(d), id, ep, title, "c", genres, min)

    @Test fun maratonSebulanLalu() {
        val f = FlashbackLogic.pick((1..4).map { row("2026-12-05", 7, it, 23) } + row("2026-12-05", 8, 1, 30) + row("2026-12-06", 9, 1, 500), today)!!
        assertEquals("Sebulan lalu, 5 Desember", f.whenLine); assertEquals("Kamu maraton 4 episode dalam sehari", f.line); assertEquals(7, f.animeId); assertEquals("Episode 1 sampai 4 · 1 jam 32 menit", f.detail)
    }

    @Test fun yangLebihLamaDidahulukan() = assertEquals("Setahun lalu, 5 Januari", FlashbackLogic.pick(listOf(row("2026-12-05", 1, 1, 90), row("2026-01-05", 2, 5)), today)?.whenLine)

    @Test fun judulDewasaTidakDisebut() {
        assertNull(FlashbackLogic.pick(listOf(row("2026-12-05", 1, 1, 90, "Drama,Erotica"), row("2026-12-05", 2, 1, 90, "HENTAI")), today))
        assertEquals(3, FlashbackLogic.pick(listOf(row("2026-12-05", 1, 1, 90, "Erotica"), row("2026-12-05", 3, 1, 5)), today)?.animeId)
        assertNull(FlashbackLogic.pick(listOf(row("2026-12-05", 1, 1, 0), row("2026-12-05", 1, 1, 9, title = " ")), today)); assertNull(FlashbackLogic.pick(emptyList(), today))
    }

    /** 31 Maret: bulan lalu tidak punya tanggal 31, jadi tidak dilihat. */
    @Test fun tanggalTidakDipaksakan() {
        assertEquals(listOf("Dua tahun lalu", "Setahun lalu"), FlashbackLogic.days(LocalDate.of(2027, 3, 31)).map { it.second }.filter { "tahun" in it })
        assertTrue(FlashbackLogic.days(LocalDate.of(2027, 3, 31)).none { it.second == "Sebulan lalu" })
    }

    @Test fun tulisanEpisodeDanWaktu() {
        assertEquals("Episode 3", FlashbackLogic.span(listOf(3))); assertEquals("Episode 2 dan 3", FlashbackLogic.span(listOf(2, 3))); assertEquals("Episode 1, 4 dan 9", FlashbackLogic.span(listOf(1, 4, 9))); assertEquals("4 episode", FlashbackLogic.span(listOf(1, 3, 4, 9)))
        assertEquals("59 menit", FlashbackLogic.time(59)); assertEquals("1 jam", FlashbackLogic.time(60)); assertEquals("2 jam 5 menit", FlashbackLogic.time(125))
    }

    @Test fun rekapBulanLaluLimaHariPertama() {
        assertEquals(YearMonth.of(2026, 12), FlashbackLogic.fresh(LocalDate.of(2027, 1, 1))); assertEquals(YearMonth.of(2026, 12), FlashbackLogic.fresh(today)); assertNull(FlashbackLogic.fresh(LocalDate.of(2027, 1, 6)))
        assertEquals("Desember 2026", FlashbackLogic.monthName(YearMonth.of(2026, 12)))
    }

    // ---- efek masuk chat ----
    private fun diff(key: String, ref: String, more: String) = """{"event":"presence_diff","payload":{"joins":{"$key":{"metas":[{"phx_ref":"$ref"$more}]}},"leaves":{}}}"""

    @Test fun yangBaruMasukTerbacaSekali() {
        val b = PresenceBook()
        b.handle("""{"event":"presence_state","payload":{"lama":{"metas":[{"phx_ref":"0","enter":"flame","name":"Lama","sid":"l"}]}}}"""); assertTrue(b.arrivals("aku").isEmpty(), "yang sudah di sana tidak masuk lagi")
        b.handle(diff("u1", "1", ""","enter":"portal","name":"Tegar","avatar":"a","sid":"s1"""")); b.handle(diff("u2", "2", "")); b.handle(diff("aku", "3", ""","enter":"flame","name":"Aku","sid":"aku""""))
        assertEquals(listOf("Tegar" to EnterFx.PORTAL), b.arrivals("aku").map { it.name to it.fx }); assertTrue(b.arrivals("aku").isEmpty())
        b.handle(diff("u3", "4", ""","enter":"efek-versi-depan","name":"X","sid":"s3"""")); assertEquals(EnterFx.NONE, b.arrivals("aku").single().fx)
    }

    @Test fun kabarMasukIkutDikirim() {
        val s = PresenceBook.track("t", "1", "now", false, "Rexxa", "foto", "sid1", "sakura"); for (w in listOf("\"enter\":\"sakura\"", "\"name\":\"Rexxa\"", "\"sid\":\"sid1\"")) assertTrue(w in s, w); assertFalse("typing" in s)
        assertFalse("enter" in PresenceBook.track("t", "1", "now", true, "Rexxa", "foto", "sid1")); assertFalse("name" in PresenceBook.track("t", "1", "now", false, "Rexxa", "foto", "sid1"))
    }

    /** Aplikasi lama tidak kenal nameplate, jadi efek biasanya tetap ikut dikirim. */
    @Test fun nameplateIkutDikirim() {
        val id = "0a1b2c3d-0000-4000-8000-0a1b2c3d4e5f"; val s = PresenceBook.track("t", "1", "now", false, "R", "f", "s", "stardust", id); assertTrue("\"plate\":\"$id\"" in s && "\"enter\":\"stardust\"" in s)
        val b = PresenceBook(); b.handle(diff("u1", "1", ""","enter":"stardust","plate":"$id","name":"A","sid":"x"""")); assertEquals(id, b.arrivals("aku").single().plate)
        b.handle(diff("u2", "2", ""","enter":"stardust","plate":"../jahat","name":"B","sid":"y"""")); assertEquals("", b.arrivals("aku").single().plate)
    }

    @Test fun satuOrangSekaliDalamLimaMenit() {
        val g = EntranceGate(); assertTrue(g.pass("a", 1_000, 0)); assertFalse(g.pass("a", 200_000, 0)); assertTrue(g.pass("b", 1_000, 1)); assertFalse(g.pass("c", 1_000, EntranceGate.MAX)); assertTrue(g.pass("a", 1_000 + EntranceGate.GAP_MS, 0))
    }
}
