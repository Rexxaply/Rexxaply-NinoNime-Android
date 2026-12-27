import com.ninonime.app.ui.player.SeekGesture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse

class SeekGestureTest {
    @Test fun deltaProportional() {
        assertEquals(100_000L, SeekGesture.deltaMs(1000f, 1000f))
        assertEquals(-50_000L, SeekGesture.deltaMs(-500f, 1000f))
        assertEquals(0L, SeekGesture.deltaMs(300f, 0f))
    }
    @Test fun previewClamped() {
        assertEquals(70_000L, SeekGesture.preview(60_000, 100f, 1000f, 600_000))      // +10 dtk
        assertEquals(0L, SeekGesture.preview(5_000, -900f, 1000f, 600_000))
        assertEquals(600_000L, SeekGesture.preview(590_000, 900f, 1000f, 600_000))
        assertEquals(42_000L, SeekGesture.preview(42_000, 500f, 1000f, 0))            // tanpa durasi: tetap
    }
    @Test fun edgeStart() {
        assertTrue(SeekGesture.isEdgeStart(10f, 1000f, 24f))
        assertTrue(SeekGesture.isEdgeStart(990f, 1000f, 24f))
        assertFalse(SeekGesture.isEdgeStart(500f, 1000f, 24f))
    }
    @Test fun fractionBounds() {
        assertEquals(0.5f, SeekGesture.fraction(50, 100))
        assertEquals(1f, SeekGesture.fraction(500, 100))
        assertEquals(0f, SeekGesture.fraction(5, 0))
    }
    @Test fun formats() {
        assertEquals("01:05", SeekGesture.clock(65_000, false))
        assertEquals("1:01:05", SeekGesture.clock(3_665_000, true))
        assertEquals("00:00", SeekGesture.clock(-5, false))
        assertEquals("02:15 / 24:00", SeekGesture.label(135_000, 1_440_000))
        assertEquals("0:02:15 / 1:30:00", SeekGesture.label(135_000, 5_400_000))
        assertEquals("+00:12", SeekGesture.deltaLabel(12_400))
        assertEquals("-00:08", SeekGesture.deltaLabel(-8_000))
        assertEquals("+00:00", SeekGesture.deltaLabel(0))
    }
    @Test fun scrubThrottle() {
        assertTrue(SeekGesture.shouldScrubSeek(1000, 0, 5_000, -1))          // seek pertama
        assertFalse(SeekGesture.shouldScrubSeek(1100, 1000, 6_000, 5_000))   // <250 ms
        assertTrue(SeekGesture.shouldScrubSeek(1250, 1000, 6_000, 5_000))
        assertFalse(SeekGesture.shouldScrubSeek(2000, 1000, 5_000, 5_000))   // tujuan sama: tidak perlu seek
    }
}

class SkipStackTest {
    private val S = com.ninonime.app.ui.player.SkipStack
    @Test fun stacksSameSide() {
        var s = S.tap(null, true, 0)
        assertEquals("+5s", S.label(s)); assertEquals(5_000L, s.totalMs)
        s = S.tap(s, true, 600); s = S.tap(s, true, 1_200)       // tiap ketukan memperpanjang jendela
        assertEquals("+15s", S.label(s)); assertEquals(15_000L, s.totalMs)
    }
    @Test fun windowExpiresResets() {
        val s = S.tap(null, false, 0)
        assertEquals("-5s", S.label(s)); assertEquals(-5_000L, s.totalMs)
        assertFalse(S.active(s, 700))
        assertEquals("-5s", S.label(S.tap(s, false, 700)))       // jendela habis → mulai lagi
    }
    @Test fun oppositeSideResets() {
        var s = S.tap(null, true, 0); s = S.tap(s, true, 100)
        s = S.tap(s, false, 200)
        assertEquals("-5s", S.label(s)); assertEquals(1, s.count)
    }
}

/** Rangkaian ketuk ganda dan kendali pemutar. [Screen] meniru pemutarnya: menjalankan hasil [SkipFlow] seperti PlayerControls. */
class SkipFlowTest {
    private val F = com.ninonime.app.ui.player.SkipFlow
    private class Screen(var shown: Boolean) {
        val F = com.ninonime.app.ui.player.SkipFlow; val S = com.ninonime.app.ui.player.SkipStack
        var run = com.ninonime.app.ui.player.SkipRun(); var seek = 0L; var now = 1_000L
        val seenShown = ArrayList<Boolean>()      // tiap perubahan tampilan kendali utama
        val seenBar = ArrayList<Boolean>()        // tiap perubahan tampilan bilah waktu
        val bar get() = F.seekBar(run, shown)
        val lift get() = F.subtitleLift(run, shown, full = true)
        val pageLift get() = F.subtitleLift(run, shown, full = false)
        private var lastBar = shown
        private fun note() { if (bar != lastBar) { lastBar = bar; seenBar += bar } }
        private var fadeAt: Long? = null; private var endAt: Long? = null
        private fun show(v: Boolean) { if (v != shown) { shown = v; seenShown += v } }
        fun tap(fwd: Boolean) {
            run = F.tap(run, fwd, now, shown)
            if (run.first == null) { show(false); seek += if (fwd) S.STEP_MS else -S.STEP_MS; fadeAt = now + S.WINDOW_MS; endAt = null }
            note()
        }
        fun pass(ms: Long) {
            val until = now + ms
            while (now < until) {
                now++
                run.first?.let { if (now - it.at >= S.DOUBLE_TAP_MS) { val v = F.showAfterSingle(run); run = F.single(run); show(v) } }
                if (fadeAt == now) { run = F.fade(run); fadeAt = null; endAt = now + F.FADE_MS }
                if (endAt == now) { if (run.restoreControlsOnEnd) show(true); run = F.end(run); endAt = null }
                note()
            }
        }
        fun double(fwd: Boolean = true) { tap(fwd); pass(150); tap(fwd) }
        val label get() = run.stack?.let(S::label)
    }

    @Test fun caseA_controlsHideThenComeBack() {
        val p = Screen(shown = true)
        p.tap(true); assertTrue(p.shown)                       // ketukan pertama belum mengubah apa pun
        p.pass(150); p.tap(true)
        assertFalse(p.shown); assertTrue(p.run.restoreControlsOnEnd); assertEquals("+5s", p.label); assertEquals(5_000L, p.seek)
        p.pass(640); assertFalse(p.shown)
        p.pass(20); assertEquals(null, p.label); assertFalse(p.shown)      // tulisannya masih memudar
        p.pass(F.FADE_MS); assertTrue(p.shown); assertFalse(p.run.running)
        assertEquals(listOf(false, true), p.seenShown)
    }

    @Test fun caseA_seekBarNeverLeaves() {
        val p = Screen(shown = true); p.double(); assertFalse(p.shown); assertTrue(p.bar)
        for (n in 2..4) { p.pass(300); p.tap(true); assertFalse(p.shown, "kendali utama"); assertTrue(p.bar, "bilah waktu"); assertEquals(n * 5_000L, p.seek); assertEquals(68, p.lift); assertEquals(20, p.pageLift) }
        p.pass(660); assertEquals(null, p.label); assertFalse(p.shown); assertTrue(p.bar)      // tulisannya masih memudar
        p.pass(F.FADE_MS); assertTrue(p.shown); assertTrue(p.bar)
        assertEquals(listOf(false, true), p.seenShown); assertTrue(p.seenBar.isEmpty(), "bilah waktu sempat berkedip: ${p.seenBar}")
    }

    @Test fun caseB_onlySeekBarComesAndGoes() {
        val p = Screen(shown = false); assertFalse(p.bar); assertEquals(0, p.lift)
        p.tap(true); assertFalse(p.bar)                        // ketukan pertama belum tentu ketuk ganda
        p.pass(150); p.tap(true); assertTrue(p.bar); assertFalse(p.shown); assertEquals(36, p.lift); assertEquals(20, p.pageLift)
        for (n in 2..4) { p.pass(300); p.tap(true); assertTrue(p.bar); assertFalse(p.shown); assertFalse(p.run.restoreControlsOnEnd) }
        assertEquals(20_000L, p.seek)
        p.pass(660); assertTrue(p.bar); p.pass(F.FADE_MS); assertFalse(p.bar); assertFalse(p.shown); assertEquals(0, p.lift); assertEquals(0, p.pageLift)
        p.pass(5_000); assertEquals(listOf(true, false), p.seenBar); assertTrue(p.seenShown.isEmpty(), "kendali utama sempat berkedip: ${p.seenShown}")
    }

    /** Mode tegak: dasar teks CC (jarak ini + 6% tinggi sisanya, bawaan pemutar) sedikit di atas titik merah yang puncaknya 25 dp. */
    @Test fun pageSubtitleSitsRightAboveTheSeekBar() {
        val lift = F.subtitleLift(com.ninonime.app.ui.player.SkipRun(), controlsShown = true, full = false)
        for (h in listOf(202f, 216f, 232f)) assertTrue(lift + .06f * (h - lift) in 30f..34f, "tinggi video $h")
    }

    @Test fun seekBarFollowsControlsAndScrubOutsideARun() {
        val idle = com.ninonime.app.ui.player.SkipRun()
        assertTrue(F.seekBar(idle, controlsShown = true)); assertFalse(F.seekBar(idle, controlsShown = false))
        assertTrue(F.seekBar(idle, controlsShown = false, scrubbing = true))
        val p = Screen(shown = false); p.tap(true); p.pass(400); assertTrue(p.shown); assertTrue(p.bar)      // ketukan tunggal: keduanya
        p.tap(true); p.pass(400); assertFalse(p.shown); assertFalse(p.bar)
    }

    @Test fun caseB_controlsStayHidden() {
        val p = Screen(shown = false)
        p.double(); assertFalse(p.run.restoreControlsOnEnd); assertEquals("+5s", p.label)
        p.pass(5_000)
        assertFalse(p.shown); assertTrue(p.seenShown.isEmpty(), "kendali sempat berkedip: ${p.seenShown}"); assertFalse(p.run.running)
    }

    @Test fun stackingNeverOverwritesRestore() {
        for (shown in listOf(true, false)) {
            val p = Screen(shown); p.double()
            for (n in 2..6) { p.pass(300); p.tap(true); assertEquals("+${n * 5}s", p.label); assertEquals(shown, p.run.restoreControlsOnEnd, "ketukan $n") }
            assertEquals(30_000L, p.seek); p.pass(2_000); assertEquals(shown, p.shown)
            assertEquals(if (shown) listOf(false, true) else emptyList(), p.seenShown)
        }
    }

    @Test fun switchingSideKeepsRestore() {
        val p = Screen(shown = true); p.double(true); p.pass(200)
        p.tap(false); assertEquals("-5s", p.label); assertTrue(p.run.restoreControlsOnEnd)
        p.pass(200); p.tap(false); assertEquals("-10s", p.label); assertEquals(-5_000L, p.seek)
        p.pass(2_000); assertTrue(p.shown)
    }

    @Test fun newDoubleTapWhileFadingKeepsRestore() {
        for (gap in listOf(660L, 700L, 800L, 860L, 900L)) for (shown in listOf(true, false)) {
            val p = Screen(shown); p.double(); p.pass(gap); p.double(); assertEquals("+5s", p.label)
            assertEquals(shown, p.run.restoreControlsOnEnd, "jeda $gap"); p.pass(3_000); assertEquals(shown, p.shown, "jeda $gap")
        }
    }

    @Test fun autoHideBetweenTheTwoTapsIsStillCaseA() {
        val p = Screen(shown = true); p.tap(true); p.pass(100); p.shown = false      // waktu sembunyi otomatis habis di antara dua ketukan
        p.pass(100); p.tap(true); assertTrue(p.run.restoreControlsOnEnd); p.pass(2_000); assertTrue(p.shown)
    }

    @Test fun singleTapTogglesOnlyAfterTheWait() {
        val p = Screen(shown = false); p.tap(true); p.pass(299); assertFalse(p.shown)
        p.pass(1); assertTrue(p.shown); assertEquals(0L, p.seek)
        p.pass(1_000); p.tap(false); p.pass(400); assertFalse(p.shown)
        p.pass(400); p.tap(true); p.pass(350); p.tap(true); p.pass(400); assertEquals(0L, p.seek)      // terlalu lambat: dua ketukan tunggal
    }
}
