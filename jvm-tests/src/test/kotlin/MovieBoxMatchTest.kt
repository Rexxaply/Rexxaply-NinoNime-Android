package com.ninonime.app.data.source.drama

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Normalisasi & pemilihan kandidat MovieBox; harus konservatif supaya tidak salah judul. */
class MovieBoxMatchTest {
    @Test fun norm_membuangTagTahunTandaBacaDanDiakritik() {
        assertEquals("my demon", MovieBoxMatch.norm("My Demon [Indonesian] (2023)"))
        assertEquals("amelie", MovieBoxMatch.norm("Amélie"))
        assertEquals("yumis cells", MovieBoxMatch.norm("Yumi's Cells"))
        assertEquals("", MovieBoxMatch.norm("  [Hindi]  "))
    }

    @Test fun sameTitle_persisAtauSemuaKata() {
        assertTrue(MovieBoxMatch.sameTitle("The Remarried Empress", "the remarried empress"))
        assertTrue(MovieBoxMatch.sameTitle("My Demon", "My Demon [Indonesian]"))
        assertTrue(MovieBoxMatch.sameTitle("Queen of Tears", "Queen of Tears (2024)"))
        assertFalse(MovieBoxMatch.sameTitle("My Demon", "My Dearest"))
        assertTrue(MovieBoxMatch.sameTitle("The", "The"))
        assertFalse(MovieBoxMatch.sameTitle("The", "Queen"))
    }

    @Test fun pick_mengutamakanJudulPersisTahunDanJenis() {
        val items = listOf(
            MbCandidate("My Demon", "a", 2020, false, true),
            MbCandidate("My Demon", "b", 2023, false, true),
            MbCandidate("My Demon", "c", 2023, true, true),
            MbCandidate("Another Show", "d", 2023, false, true),
        )
        assertEquals("c", MovieBoxMatch.pick(items, "My Demon", "", 2023, true)?.detailPath)
        assertEquals("b", MovieBoxMatch.pick(items, "My Demon", "", 2023, false)?.detailPath)
    }

    @Test fun pick_tanpaKecocokanNull() {
        val items = listOf(MbCandidate("Another Show", "d", 2023, false, true))
        assertNull(MovieBoxMatch.pick(items, "My Demon", "", 2023, false))
    }

    @Test fun pick_altJudulDipakaiBilaJudulUtamaTidakAda() {
        val items = listOf(MbCandidate("My Demon", "a", 2023, false, true))
        assertEquals("a", MovieBoxMatch.pick(items, "Iblisku", "My Demon", null, false)?.detailPath)
    }

    @Test fun langTag_mengenaliPenandaBahasaDanDub() {
        assertEquals("indonesian", MovieBoxMatch.langTag("KPop Demon Hunters [Indonesian]"))
        assertEquals("hindi dub", MovieBoxMatch.langTag("KPop Demon Hunters [Hindi Dub]"))
        assertEquals("dub", MovieBoxMatch.langTag("My Demon (Dub)"))
        assertNull(MovieBoxMatch.langTag("Queen of Tears (2024)"))
        assertNull(MovieBoxMatch.langTag("KPop Demon Hunters"))
    }

    @Test fun pick_judulBersihMengalahkanVersiDub() {
        val items = listOf(
            MbCandidate("KPop Demon Hunters [Indonesian]", "dub", 2025, true, true),
            MbCandidate("KPop Demon Hunters", "clean", 2025, true, true),
        )
        assertEquals("clean", MovieBoxMatch.pick(items, "KPop Demon Hunters", "", 2025, true)?.detailPath)
    }

    @Test fun pick_menolakKandidatBedaTahunJauh() {
        // "Resident Evil" (2026) tidak boleh diputar dengan berkas "Resident Evil" (2002) walau judulnya persis sama
        val items = listOf(MbCandidate("Resident Evil", "old", 2002, true, true))
        assertNull(MovieBoxMatch.pick(items, "Resident Evil", "", 2026, true))
        assertEquals(0, MovieBoxMatch.score(items[0], "Resident Evil", "", 2026, true))
        // beda satu tahun masih diterima (tanggal rilis sumber sering bergeser)
        val near = listOf(MbCandidate("Resident Evil", "near", 2025, true, true))
        assertEquals("near", MovieBoxMatch.pick(near, "Resident Evil", "", 2026, true)?.detailPath)
        // tahun salah satu sisi tidak diketahui → judul persis tetap dipakai
        assertEquals("old", MovieBoxMatch.pick(items, "Resident Evil", "", null, true)?.detailPath)
        assertEquals("old", MovieBoxMatch.pick(listOf(MbCandidate("Resident Evil", "old", null, true, true)), "Resident Evil", "", 2026, true)?.detailPath)
    }

    @Test fun cleanIndices_memilihJudulBersihWalauMunculBelakangan() {
        val titles = listOf(
            "KPop Demon Hunters [Indonesian]",
            "KPop Demon Hunters",
            "Zootopia 2",
            "KPop Demon Hunters (Dub)",
        )
        assertEquals(listOf(1, 2), MovieBoxMatch.cleanIndices(titles))
    }

    @Test fun episodeOf_filmSelaluNol() {
        assertEquals(0 to 0, MovieBoxMatch.episodeOf(emptyList(), 0, 0, true))
    }

    @Test fun episodeOf_seasonDanNomorHarusAda() {
        val seasons = listOf(MbSeason(1, 16), MbSeason(2, 12))
        assertEquals(2 to 5, MovieBoxMatch.episodeOf(seasons, 2, 5, false))
        assertEquals(1 to 16, MovieBoxMatch.episodeOf(seasons, 1, 16, false))
        assertNull(MovieBoxMatch.episodeOf(seasons, 2, 13, false))
        assertNull(MovieBoxMatch.episodeOf(seasons, 3, 1, false))
        assertNull(MovieBoxMatch.episodeOf(seasons, 1, 0, false))
    }

    @Test fun episodeOf_tanpaSeasonPakaiSatuSatunya() {
        assertEquals(1 to 3, MovieBoxMatch.episodeOf(listOf(MbSeason(1, 8)), 0, 3, false))
    }
}
