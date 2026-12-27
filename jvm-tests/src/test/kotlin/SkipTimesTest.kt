import com.ninonime.app.data.SkipRules
import com.ninonime.app.data.SkipSegment
import com.ninonime.app.data.SkipState
import com.ninonime.app.data.SkipType
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SkipTimesTest {
    private val op = SkipSegment(SkipType.INTRO, 90_000, 160_000)          // 1:30 sampai 2:40
    private val ed = SkipSegment(SkipType.ENDING, 1_290_000, 1_380_000)
    private val dur = 1_440_000L
    private fun result(type: String, from: String, to: String) = """{"interval":{"startTime":$from,"endTime":$to},"skipType":"$type","skipId":"x","episodeLength":1440.022}"""
    private fun body(vararg r: String) = """{"found":true,"results":[${r.joinToString(",")}],"message":"Successfully found skip times","statusCode":200}"""

    // ---- jawaban AniSkip
    @Test fun parsesOpAndEd() {
        assertEquals(listOf(op, ed), SkipRules.parse(body(result("ed", "1290", "1380"), result("op", "90", "160"))))
        assertEquals(listOf(SkipSegment(SkipType.INTRO, 0, 96_252)), SkipRules.parse(body(result("op", "0", "96.252"))))      // jawaban sungguhan: Frieren episode 1
    }

    @Test fun nothingFoundIsAnEmptyList() {
        assertEquals(emptyList(), SkipRules.parse("""{"found":false,"results":[],"message":"No skip times found","statusCode":404}"""))
        assertEquals(emptyList(), SkipRules.parse(body()))
    }

    @Test fun unreadableAnswerIsAFailureNotEmpty() {
        for (s in listOf("", "<html>502</html>", "[]", "{}", """{"found":true}""", """{"found":true,"results":5}""")) assertNull(SkipRules.parse(s), s)
    }

    @Test fun brokenRowsAreSkipped() {
        assertEquals(listOf(op), SkipRules.parse(body(
            "7", """{"skipType":"op"}""", result("recap", "0", "60"), result("mixed-op", "0", "60"), result("op", "-5", "60"), result("op", "160", "90"),
            result("op", "10", "11"), result("ed", "0", "900"), result("op", "\"a\"", "5"), result("op", "90", "160"), result("op", "200", "290"))))
    }

    // ---- hitung mundur dan tujuan
    @Test fun countdownFollowsTheRealRemainder() {
        fun label(ms: Long) = SkipState(listOf(op)).label(ms, 0)
        assertEquals("Lewati Intro (70s)", label(90_000)); assertEquals("Lewati Intro (50s)", label(110_000))
        assertEquals("Lewati Intro (1s)", label(159_000)); assertEquals("Lewati Intro (1s)", label(159_999))
        assertEquals("Lewati Intro (70s)", label(90_500)); assertEquals("Lewati Intro (69s)", label(91_000))
        assertEquals("Lewati Ending (90s)", SkipState(listOf(op, ed)).label(1_290_000, 0))
    }

    @Test fun buttonOnlyInsideItsRange() {
        for (ms in listOf(0L, 89_999L, 160_000L, 160_001L, 600_000L)) { assertNull(SkipRules.at(listOf(op), ms), "$ms"); assertEquals("", SkipState(listOf(op)).label(ms, 0)); assertNull(SkipState(listOf(op)).skip(ms, 0)) }
        assertEquals("", SkipState().label(90_000, 0))
    }

    @Test fun alwaysLandsOnTheSameSpot() {
        for (ms in listOf(90_000L, 110_000L, 125_333L, 159_000L, 159_999L)) assertEquals(160_000, SkipState(listOf(op, ed)).skip(ms, 0), "$ms")
        assertEquals(1_380_000, SkipState(listOf(op, ed)).skip(1_300_000, 0))
    }

    @Test fun buttonIsGoneAfterTheClick() {
        val s = SkipState(listOf(op))
        assertEquals(160_000, s.skip(110_000, 5_000))
        assertEquals("", s.label(160_000, 5_010))      // mendarat tepat
        assertEquals("", s.label(110_200, 5_100))      // laporan posisi lama yang masih di jalan
        assertEquals("", s.label(159_960, 9_000))      // mendarat satu gambar sebelum tujuannya
        assertNull(s.skip(110_200, 5_100))             // klik ganda
        assertEquals("Lewati Intro (60s)", s.label(100_000, 30_000))      // dimundurkan sendiri: boleh dilewati lagi
        assertEquals(160_000, s.skip(100_000, 30_000))
    }

    @Test fun targetNeverPassesTheVideo() {
        assertEquals(listOf(ed.copy(endMs = 1_350_000)), SkipRules.fit(listOf(ed), 1_350_000))
        assertEquals(emptyList(), SkipRules.fit(listOf(ed), 1_291_000)); assertEquals(emptyList(), SkipRules.fit(listOf(ed), 600_000)); assertEquals(emptyList(), SkipRules.fit(listOf(op), 0))
        assertEquals(listOf(op, ed), SkipRules.fit(listOf(op, ed), dur))
    }

    // ---- nomor episode
    @Test fun onlyWholeEpisodesAreAsked() {
        assertEquals(12, SkipRules.episodeNo(12, "12", "TV")); assertEquals(12, SkipRules.episodeNo(12, "", "TV")); assertEquals(3, SkipRules.episodeNo(3, "003.0", "TV"))
        assertNull(SkipRules.episodeNo(14, "12.5", "TV")); assertNull(SkipRules.episodeNo(15, "OVA", "TV")); assertNull(SkipRules.episodeNo(0, "0", "TV"))
        assertEquals(1, SkipRules.episodeNo(1, "Movie", "Movie"))
    }

    // ---- bab bawaan video (PC)
    private fun chapters(s: String, d: Long = dur) = SkipRules.fromChapters(Json.parseToJsonElement(s), d)
    @Test fun chaptersNamedAfterTheSongs() {
        assertEquals(listOf(op, ed), chapters("""[{"title":"Part A","time":160},{"title":"Prologue","time":0},{"title":"OP","time":90.0},{"title":"Ending","time":1290},{"title":"Preview","time":1380}]"""))
        assertEquals(listOf(ed.copy(endMs = dur)), chapters("""[{"title":"Episode","time":0},{"title":"ED2","time":1290}]"""))
        assertEquals(SkipType.INTRO, chapters("""[{"title":"Intro","time":0},{"title":"Episode","time":80}]""").single().type)
        assertEquals(SkipType.INTRO, chapters("""[{"title":"Opening","time":0},{"title":"Episode","time":80}]""").single().type)
    }

    @Test fun otherChaptersAreIgnored() {
        assertEquals(emptyList(), chapters("""[{"title":"Chapter 1","time":0},{"title":"Stop","time":90},{"title":"Edge","time":200},{"time":300}]"""))
        assertEquals(emptyList(), chapters("[]")); assertEquals(emptyList(), SkipRules.fromChapters(null, dur))
        assertTrue(chapters("""[{"title":"OP","time":0},{"title":"B","time":900}]""").isEmpty())      // 15 menit: bukan lagu pembuka
    }
}
