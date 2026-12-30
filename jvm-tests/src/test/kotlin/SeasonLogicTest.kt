package com.ninonime.app.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SeasonLogicTest {
    @Test fun kodeEpisode_bolakBalik() {
        assertEquals(2005, EpCode.code(2, 5))
        assertEquals(2, EpCode.season(2005)); assertEquals(5, EpCode.no(2005))
        assertEquals(99_999, EpCode.code(99, 999))
        // tanpa season / film: nomor biasa
        assertEquals(0, EpCode.season(1)); assertEquals(1, EpCode.no(1))
    }

    @Test fun kodeEpisode_dibatasi() {
        assertEquals(EpCode.code(99, 999), EpCode.code(500, 5000))
    }

    @Test fun pengelompokan_perSeason_terurut() {
        val g = SeasonLogic.group(listOf(2002, 1001, 2001, 1002, 1003))
        assertEquals(listOf(1, 2), g.map { it.season })
        assertEquals(listOf(1001, 1002, 1003), g[0].nums)
        assertEquals(listOf(2001, 2002), g[1].nums)
        assertFalse(SeasonLogic.isFlat(g))
    }

    @Test fun daftarLurus_tanpaChip() {
        assertTrue(SeasonLogic.isFlat(SeasonLogic.group((1..12).toList())))     // Anime/Donghua & series satu daftar
        assertTrue(SeasonLogic.isFlat(SeasonLogic.group(listOf(1001, 1002))))   // satu season
        assertTrue(SeasonLogic.isFlat(SeasonLogic.group(emptyList())))
    }

    @Test fun seasonAwal_dariTontonanTerakhir() {
        val g = SeasonLogic.group(listOf(1001, 1002, 2001, 2002))
        assertEquals(2, SeasonLogic.initialSeason(g, 2001))
        assertEquals(1, SeasonLogic.initialSeason(g, null))
        assertEquals(1, SeasonLogic.initialSeason(g, 9999))        // kode tak dikenal → season pertama
    }

    @Test fun episodeBerikutnya_melintasiSeason() {
        val c = listOf(1001, 1002, 2001)
        assertEquals(1002, SeasonLogic.nextAfter(c, 1001))
        assertEquals(2001, SeasonLogic.nextAfter(c, 1002))         // bukan 1003
        assertNull(SeasonLogic.nextAfter(c, 2001))
    }

    @Test fun film_satuItem() {
        assertTrue(SeasonLogic.isSingle("Movie", 1))
        assertTrue(SeasonLogic.isSingle("movie", 0))
        assertFalse(SeasonLogic.isSingle("Series", 1))
        assertFalse(SeasonLogic.isSingle("Movie", 3))
    }

    @Test fun label_hanyaUntukDrama() {
        assertEquals("S2 · E5", EpCode.label(ContentCategory.DRAMA, 2005))
        assertEquals("Episode 7", EpCode.label(ContentCategory.DRAMA, 7))
        // Anime bernomor besar TIDAK boleh diurai sebagai season
        assertEquals("Episode 1180", EpCode.label(ContentCategory.ANIME, 1180))
        assertEquals("Episode 1180", EpCode.label(ContentCategory.DONGHUA, 1180))
        assertEquals("Eps 1180", EpCode.eps(ContentCategory.ANIME, 1180))
        assertEquals("1180", EpCode.cell(ContentCategory.ANIME, 1180))
        assertEquals("5", EpCode.cell(ContentCategory.DRAMA, 2005))
        assertEquals("S2 · E5", EpCode.short(ContentCategory.DRAMA, 2005))
        assertEquals("1180", EpCode.short(ContentCategory.ANIME, 1180))
    }

    @Test fun tombolTontonDiBanner() {
        // belum pernah ditonton: episode paling awal, apa pun urutan daftarnya
        assertEquals(1, SeasonLogic.start(listOf(12, 3, 1), null))
        assertEquals(1001, SeasonLogic.start(listOf(2001, 1002, 1001), null))
        // pernah ditonton: lanjut dari sana, juga di season lain
        assertEquals(3, SeasonLogic.start(listOf(12, 3, 1), 3))
        assertEquals(2001, SeasonLogic.start(listOf(2001, 1002, 1001), 2001))
        // episode di riwayat sudah tidak ada di sumbernya
        assertEquals(1, SeasonLogic.start(listOf(1, 2), 9))
        assertNull(SeasonLogic.start(emptyList(), 4))
    }

    @Test fun chip() {
        assertEquals("Season 3", SeasonLogic.chipLabel(3))
        assertEquals("Lainnya", SeasonLogic.chipLabel(0))
    }
}
