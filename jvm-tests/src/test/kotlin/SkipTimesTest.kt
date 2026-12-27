import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.SkipAction
import com.ninonime.app.data.SkipPlan
import com.ninonime.app.data.SkipRules
import com.ninonime.app.data.SkipSegment
import com.ninonime.app.data.SkipState
import com.ninonime.app.data.SkipType
import com.ninonime.app.data.source.SourceRanges
import com.ninonime.app.ui.player.SkipFlow
import com.ninonime.app.ui.player.SkipRun
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SkipTimesTest {
    private val op = SkipSegment(SkipType.INTRO, 90_000, 160_000)          // 1:30 sampai 2:40
    private val ed = SkipSegment(SkipType.ENDING, 1_290_000, 1_380_000)
    private val dur = 1_440_000L
    /** Tulisan tombolnya selama kendali tampil. */
    private fun SkipState.label(posMs: Long, durMs: Long, hasNext: Boolean, nowMs: Long) = button(posMs, durMs, hasNext, nowMs)?.takeIf { it.visible(controls = true) }?.text.orEmpty()
    private fun SkipState.label(posMs: Long, nowMs: Long) = label(posMs, dur, false, nowMs)
    /** Tujuan lompatan di episode terakhir. */
    private fun SkipState.skip(posMs: Long, nowMs: Long) = (click(posMs, dur, false, nowMs) as SkipAction.Seek?)?.ms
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

    // ---- jenis konten
    @Test fun planFollowsTheRealSource() {
        assertEquals(SkipPlan.LOOKUP, SkipRules.plan(ContentCategory.ANIME, 5114)); assertEquals(SkipPlan.GUESS, SkipRules.plan(ContentCategory.DONGHUA, 910_001))
        for (o in listOf(SourceRanges.KURONIME, SourceRanges.ANIMASU, SourceRanges.SAMEHADAKU, SourceRanges.NINO3, SourceRanges.NINO4, SourceRanges.ALQANIME)) assertEquals(SkipPlan.LOOKUP, SkipRules.plan(ContentCategory.ANIME, o + 7), "$o")
        assertEquals(SkipPlan.GUESS, SkipRules.plan(ContentCategory.ANIME, SourceRanges.ANICHIN + 7))
        // judul rintisan tanpa kategori dianggap Anime; idnya tetap menunjukkan Film & Drama
        for (o in listOf(SourceRanges.KISSKH, SourceRanges.VIP, SourceRanges.BLURAYUFR, SourceRanges.DRAMA, SourceRanges.TAP2PLAY)) for (c in listOf(ContentCategory.DRAMA, ContentCategory.ANIME)) assertEquals(SkipPlan.NONE, SkipRules.plan(c, o + 7), "$o $c")
        assertEquals(SkipPlan.NONE, SkipRules.plan(ContentCategory.DRAMA, 12)); assertEquals(SkipPlan.NONE, SkipRules.plan(ContentCategory.MATURE, 12))
    }

    @Test fun dramaNeverHasAButton() {
        val s = SkipState()
        for (ms in 0..dur step 1_000) { assertEquals("", s.label(ms, dur, true, 99_999)); assertNull(s.click(ms, dur, true, 99_999)) }
    }

    // ---- ending pindah episode
    @Test fun knownEndingGoesToTheNextEpisode() {
        val s = SkipState(listOf(op, ed), guess = true)
        assertEquals("Lewati Ending (80s)", s.label(1_300_000, dur, true, 0)); assertEquals(SkipAction.Next, s.click(1_300_000, dur, true, 0))
        assertEquals("", s.label(1_300_400, dur, true, 400)); assertNull(s.click(1_300_400, dur, true, 400))      // klik ganda tidak melompati dua episode
        assertEquals(SkipAction.Seek(160_000), s.click(100_000, dur, true, 9_000))      // intro tetap ke akhir bagiannya
        assertEquals(SkipAction.Seek(1_380_000), SkipState(listOf(ed), guess = true).click(1_300_000, dur, false, 0))      // episode terakhir atau film
    }

    // ---- tombol cadangan
    private val guess get() = SkipState(guess = true)
    @Test fun guessedIntroJumpsNinetySecondsOnce() {
        val s = guess
        for (ms in listOf(0L, 60_000L, 299_999L)) assertEquals("Lewati Intro (+90s)", s.label(ms, dur, true, 0), "$ms")
        assertEquals("", s.label(300_000, dur, true, 0)); assertEquals("", s.label(700_000, dur, true, 0))
        assertEquals(SkipAction.Seek(100_000), s.click(10_000, dur, true, 0))
        assertEquals("", s.label(100_000, dur, true, 60_000)); assertEquals("", s.label(0, dur, true, 60_000)); assertNull(s.click(0, dur, true, 60_000))      // sekali per episode
        assertEquals("Lewati Ending", s.label(dur - 60_000, dur, true, 60_000))      // jenis lain tidak ikut hilang
        assertEquals("", s.loaded(emptyList()).label(0, dur, true, 60_000))      // ganti server tidak memunculkannya lagi
    }

    @Test fun guessedIntroNeedsRoom() {
        for (d in listOf(0L, 60_000L, 300_000L)) assertEquals("", guess.label(0, d, true, 0), "$d")
        val d = 340_000L      // sisa di bawah 90 detik: lompatannya akan keluar dari video
        assertEquals("Lewati Intro (+90s)", guess.label(200_000, d, false, 0)); assertEquals("Lewati Intro (+90s)", guess.label(250_000, d, false, 0)); assertEquals("", guess.label(250_001, d, false, 0))
        assertEquals(SkipAction.Seek(d), guess.click(250_000, d, false, 0))
    }

    @Test fun guessedEndingOnlyNearTheEndAndOnlyWithANextEpisode() {
        assertEquals("", guess.label(dur - 120_001, dur, true, 0)); assertEquals("Lewati Ending", guess.label(dur - 120_000, dur, true, 0))
        assertEquals("Lewati Ending", guess.label(dur - 15_000, dur, true, 0)); assertEquals("", guess.label(dur - 14_999, dur, true, 0))
        assertEquals("", guess.label(dur - 60_000, dur, false, 0)); assertNull(guess.click(dur - 60_000, dur, false, 0))
        val s = guess; assertEquals(SkipAction.Next, s.click(dur - 60_000, dur, true, 0)); assertEquals("", s.label(dur - 60_000, dur, true, 60_000)); assertNull(s.click(dur - 60_000, dur, true, 60_000))
    }

    @Test fun knownTypeHasNoGuess() {
        val s = SkipState(listOf(op), guess = true)
        assertEquals("", s.label(10_000, dur, true, 0)); assertEquals("Lewati Intro (70s)", s.label(90_000, dur, true, 0)); assertEquals("", s.label(200_000, dur, true, 0))
        assertEquals("Lewati Ending", s.label(dur - 60_000, dur, true, 0))
        val e = SkipState(listOf(ed), guess = true)
        assertEquals("Lewati Intro (+90s)", e.label(10_000, dur, true, 0)); assertEquals("", e.label(dur - 30_000, dur, true, 0))
    }

    // ---- selama datanya dicari
    @Test fun quickAnswerNeverShowsTheGuess() {
        val s = guess.loading(1_000)
        for (now in listOf(1_000L, 3_000L, 4_999L)) { assertEquals("", s.label(2_000, dur, true, now)); assertNull(s.click(2_000, dur, true, now)) }
        assertEquals("", s.loaded(listOf(op)).label(2_000, dur, true, 3_000)); assertEquals("Lewati Intro (70s)", s.loaded(listOf(op)).label(90_000, dur, true, 3_000))
        assertEquals("Lewati Intro (+90s)", s.loaded(emptyList()).label(2_000, dur, true, 3_000))      // tidak ada datanya: cadangan langsung tampil
    }

    @Test fun slowAnswerReplacesTheGuessUnlessItWasUsed() {
        val s = guess.loading(1_000)
        assertEquals("Lewati Intro (+90s)", s.label(95_000, dur, true, 5_000))
        assertEquals("Lewati Intro (65s)", s.loaded(listOf(op)).label(95_000, dur, true, 6_000))
        s.click(10_000, dur, true, 5_500)
        val l = s.loaded(listOf(op, ed)); assertEquals("", l.label(100_000, dur, true, 9_000)); assertEquals("Lewati Ending (80s)", l.label(1_300_000, dur, true, 9_000))
    }

    @Test fun chaptersOnlyFillWhatIsMissing() {
        val other = SkipSegment(SkipType.INTRO, 0, 80_000)
        assertEquals(listOf(op, ed), SkipRules.fill(listOf(op), listOf(other, ed))); assertEquals(listOf(other, ed), SkipRules.fill(emptyList(), listOf(other, ed))); assertEquals(listOf(op, ed), SkipRules.fill(listOf(op, ed), emptyList()))
    }

    // ---- kendali tampil atau tersembunyi
    /** Yang terlihat di layar pada [ms], dengan episode berikutnya tersedia. */
    private fun SkipState.seen(ms: Long, controls: Boolean, locked: Boolean = false, now: Long = 99_999) = button(ms, dur, true, now)?.takeIf { it.visible(controls, locked) }?.text.orEmpty()

    @Test fun knownButtonStaysWhenControlsHide() {
        val s = SkipState(listOf(op, ed), guess = true)
        for (controls in listOf(true, false)) {
            assertEquals("Lewati Intro (70s)", s.seen(90_000, controls)); assertEquals("Lewati Intro (1s)", s.seen(159_999, controls)); assertEquals("Lewati Ending (80s)", s.seen(1_300_000, controls))
            assertEquals("", s.seen(89_999, controls)); assertEquals("", s.seen(160_000, controls))      // tidak lewat dari bagiannya
            assertEquals("", s.seen(100_000, controls, locked = true)); assertEquals("", s.seen(1_300_000, controls, locked = true))
        }
        s.click(100_000, dur, true, 99_999); assertEquals("", s.seen(100_100, false))
    }

    @Test fun guessFollowsTheControls() {
        val end = dur - 60_000
        assertEquals("Lewati Intro (+90s)", guess.seen(10_000, true)); assertEquals("Lewati Ending", guess.seen(end, true))
        for (ms in 0..dur step 1_000) assertEquals("", guess.seen(ms, false), "$ms")
        assertEquals("", guess.seen(10_000, true, locked = true))
        val s = guess; assertEquals("", s.seen(10_000, false)); assertEquals("Lewati Intro (+90s)", s.seen(12_000, true))      // muncul lagi bersama kendali
        val half = SkipState(listOf(op), guess = true); assertEquals("Lewati Intro (70s)", half.seen(90_000, false)); assertEquals("", half.seen(end, false)); assertEquals("Lewati Ending", half.seen(end, true))
    }

    @Test fun doubleTapDoesNotBringTheGuess() {
        val known = SkipState(listOf(op), guess = true)
        for (before in listOf(true, false)) {      // Kasus A dan B
            var run = SkipFlow.tap(SkipRun(), true, 1_000, before); assertEquals(if (before) "Lewati Intro (+90s)" else "", guess.seen(95_000, before))
            run = SkipFlow.tap(run, true, 1_150, before)
            val controls = false      // disembunyikan oleh ketukan kedua
            assertTrue(SkipFlow.seekBar(run, controls)); assertEquals("", guess.seen(95_000, controls)); assertEquals("", guess.seen(dur - 60_000, controls))
            assertEquals("Lewati Intro (65s)", known.seen(95_000, controls))
            assertEquals(before, run.restoreControlsOnEnd); assertEquals(if (before) "Lewati Intro (+90s)" else "", guess.seen(95_000, run.restoreControlsOnEnd))      // sesudahnya
        }
    }

    @Test fun lateAnswerShowsEvenWhileControlsAreHidden() {
        val s = guess.loading(1_000)
        assertEquals("", s.seen(95_000, false, now = 9_000)); assertEquals("Lewati Intro (+90s)", s.seen(95_000, true, now = 9_000))
        val l = s.loaded(listOf(op)); assertEquals("Lewati Intro (65s)", l.seen(95_000, false, now = 9_100)); assertEquals("", l.seen(95_000, false, locked = true, now = 9_100)); assertEquals("", l.seen(80_000, true, now = 9_100))
        val used = guess.loading(1_000); used.click(10_000, dur, true, 6_000); assertEquals("", used.loaded(listOf(op)).seen(100_000, false, now = 9_100))      // sudah diklik
    }

    @Test fun dramaIsEmptyWithOrWithoutControls() { for (c in listOf(true, false)) for (ms in 0..dur step 5_000) assertEquals("", SkipState().seen(ms, c)) }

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
