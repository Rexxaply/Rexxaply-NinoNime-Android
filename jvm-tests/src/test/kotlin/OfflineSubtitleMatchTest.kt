import com.ninonime.app.data.download.OfflineSubtitleMatch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OfflineSubtitleMatchTest {
    @Test fun `nomor episode dari nama berkas subtitle Kusonime dan pola umum`() {
        assertEquals(1, OfflineSubtitleMatch.episodeOf("[Kusonime] Isekai Meikyuu de Harem Wo BD - 01.ass"))
        assertEquals(12, OfflineSubtitleMatch.episodeOf("[Kusonime] Isekai Meikyuu de Harem Wo BD - 12 END.ass"))
        assertEquals(3, OfflineSubtitleMatch.episodeOf("Subtitle/[Kusonime] Judul BD - 03.id.srt"))
        assertEquals(5, OfflineSubtitleMatch.episodeOf("Show.S01E05.1080p.WEB-DL.en.vtt"))
        assertEquals(7, OfflineSubtitleMatch.episodeOf("Judul Episode 07 (720p).ass"))
        assertEquals(8, OfflineSubtitleMatch.episodeOf("Judul Ep08.srt"))
        assertEquals(9, OfflineSubtitleMatch.episodeOf("[Group] Judul [1080p] - 09 [x265].ass"))
        assertEquals(4, OfflineSubtitleMatch.episodeOf("Judul - 04.Indonesian.ssa"))
        assertEquals(10, OfflineSubtitleMatch.episodeOf("Judul 2024 - 10.ass"))
    }

    @Test fun `angka resolusi tahun dan rentang multi-episode tidak salah dipasangkan`() {
        // 1080p/2024 bukan nomor episode
        assertNull(OfflineSubtitleMatch.episodeOf("Judul 1080p BD.ass"))
        assertNull(OfflineSubtitleMatch.episodeOf("Judul 2024.srt"))
        // satu berkas untuk episode 01-12: jangan dipasangkan ke satu episode
        assertNull(OfflineSubtitleMatch.episodeOf("[Kusonime] Judul BD - 01-12.ass"))
        assertNull(OfflineSubtitleMatch.episodeOf("Judul - 01~12.srt"))
        // font/bukan subtitle
        assertNull(OfflineSubtitleMatch.episodeOf("Font/Commie 01.ttf"))
    }

    @Test fun `bahasa dan label subtitle dikenali dari nama berkas`() {
        assertEquals("id", OfflineSubtitleMatch.languageOf("[Kusonime] Judul - 01.id.ass"))
        assertEquals("en", OfflineSubtitleMatch.languageOf("Show - 01.english.srt"))
        assertEquals("", OfflineSubtitleMatch.languageOf("[Kusonime] Judul - 01.ass"))
        assertEquals("Softsub (Indonesia)", OfflineSubtitleMatch.labelOf("Judul - 01.id.srt"))
        assertEquals("Softsub (English)", OfflineSubtitleMatch.labelOf("Show - 01.en.vtt"))
        assertEquals("Softsub", OfflineSubtitleMatch.labelOf("Judul - 01.ass"))
    }

    @Test fun `match hanya memasangkan ke episode offline yang ada dan mengutamakan ass`() {
        val subs = listOf(
            "Subtitle/[Kusonime] Judul BD - 01.srt",
            "Subtitle/[Kusonime] Judul BD - 01.ass",
            "Subtitle/[Kusonime] Judul BD - 02.ass",
            "Subtitle/[Kusonime] Judul BD - 03.ass",
            "Subtitle/[Kusonime] Judul BD - 04-12.ass",
            "Subtitle/Font/Commie.ttf",
        )
        val matched = OfflineSubtitleMatch.match(subs, listOf(1, 2, 5))
        assertEquals(setOf(1, 2), matched.keys)
        assertEquals(
            listOf("Subtitle/[Kusonime] Judul BD - 01.ass", "Subtitle/[Kusonime] Judul BD - 01.srt"),
            matched[1],
        )
        assertEquals(listOf("Subtitle/[Kusonime] Judul BD - 02.ass"), matched[2])
        assertTrue(OfflineSubtitleMatch.match(subs, emptyList()).isEmpty())
        assertTrue(OfflineSubtitleMatch.match(emptyList(), listOf(1)).isEmpty())
    }
}
