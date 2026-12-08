import com.ninonime.app.data.clip.SubtitleCues
import com.ninonime.app.data.clip.SubtitleCues.Cue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SubtitleCuesTest {
    private val vtt = "﻿WEBVTT\r\n\r\nNOTE komentar\r\n\r\nSTYLE\r\n::cue { color: red }\r\n\r\n" +
        "intro\r\n00:01.500 --> 00:03.000 align:start position:10%\r\n<c.yellow>Halo</c> &amp; <i>dunia</i>\r\n\r\n" +
        "01:02:03.450 --> 01:02:05.000\r\nBaris satu\r\nBaris dua\r\n\r\n" +
        "00:09.0 --> 00:08.0\r\nWaktu terbalik\r\n\r\n"
    private val srt = "1\n00:00:01,000 --> 00:00:02,500\n{\\an8}Satu\n\n2\n00:00:02,000 --> 00:00:04,000\nDua\n\n3\n00:00:10,000 --> 00:00:11,000\n\n"

    @Test fun parseTimeFormats() {
        assertEquals(1_500L, SubtitleCues.parseTime("00:01.500"))
        assertEquals(3_723_450L, SubtitleCues.parseTime("01:02:03.450"))
        assertEquals(1_500L, SubtitleCues.parseTime("00:01,5"))        // pecahan "5" = 500 ms
        assertNull(SubtitleCues.parseTime("abc"))
        assertNull(SubtitleCues.parseTime("00:75.000"))
    }

    @Test fun parseVttSkipsNotesStyleBadBlocksAndCleansText() {
        val c = SubtitleCues.parse(vtt)
        assertEquals(2, c.size)                                           // blok terbalik dibuang
        assertEquals(Cue(1_500, 3_000, "Halo & dunia"), c[0])             // tag, cue settings, entitas
        assertEquals(Cue(3_723_450, 3_725_000, "Baris satu\nBaris dua"), c[1])
    }

    @Test fun parseSrtStripsAssTagsAndEmptyCues() {
        val c = SubtitleCues.parse(srt)
        assertEquals(listOf(Cue(1_000, 2_500, "Satu"), Cue(2_000, 4_000, "Dua")), c)   // cue tanpa teks dibuang
    }

    @Test fun windowShiftsRelativeToStartAndClips() {
        val cues = listOf(Cue(1_000, 4_000, "A"), Cue(9_000, 12_000, "B"), Cue(20_000, 22_000, "C"))
        val w = SubtitleCues.window(cues, 3_000, 10_000)                  // klip 3..10 dtk (7 dtk)
        assertEquals(listOf(Cue(0, 1_000, "A"), Cue(6_000, 7_000, "B")), w)   // A terpotong di awal, B di akhir, C dibuang
        assertTrue(SubtitleCues.window(cues, 5_000, 5_000).isEmpty())
        assertTrue(SubtitleCues.window(cues, 13_000, 19_000).isEmpty())
    }

    @Test fun windowDropsCueTouchingBoundaryOnly() {
        val cues = listOf(Cue(0, 3_000, "A"))
        assertTrue(SubtitleCues.window(cues, 3_000, 8_000).isEmpty())     // berakhir tepat di awal klip
    }

    @Test fun textAtIsStartInclusiveEndExclusiveAndMergesOverlap() {
        val cues = listOf(Cue(1_000, 3_000, "Satu"), Cue(2_000, 4_000, "Dua"))
        assertNull(SubtitleCues.textAt(cues, 999))
        assertEquals("Satu", SubtitleCues.textAt(cues, 1_000))
        assertEquals("Satu\nDua", SubtitleCues.textAt(cues, 2_500))
        assertEquals("Dua", SubtitleCues.textAt(cues, 3_000))
        assertNull(SubtitleCues.textAt(cues, 4_000))
    }

    @Test fun limitsGuardAgainstHugeFiles() {
        val big = (1..SubtitleCues.MAX_CUES + 50).joinToString("\n\n") { "00:00:%02d.000 --> 00:00:%02d.500\nx".format(it % 60, it % 60) }
        assertEquals(SubtitleCues.MAX_CUES, SubtitleCues.parse(big).size)
        val long = SubtitleCues.parse("00:01.000 --> 00:02.000\n" + "a".repeat(2_000))
        assertEquals(SubtitleCues.MAX_TEXT, long[0].text.length)
    }
}
