package com.ninonime.app.data.source.drama

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Saringan animasi dan kepercayaan skor rak Top Drama. */
class DramaScoreTest {
    @Test fun genreAnimasiTerdeteksi() {
        for (g in listOf("Animation", "Anime", "Animasi", " animation ", "category-animation")) assertTrue(DramaScore.isAnimeGenre(g), g)
        for (g in listOf("Drama", "Romance", "", "Crime")) assertFalse(DramaScore.isAnimeGenre(g), g)
        assertTrue(DramaScore.hasAnimeGenre(listOf("Drama", "Animation")))
        assertFalse(DramaScore.hasAnimeGenre(emptyList()))
    }

    @Test fun skorSedikitSuaraDibuang() {
        assertNull(DramaScore.trusted(10.0, 1))
        assertNull(DramaScore.trusted(9.4, 49))
        assertEquals(8.2, DramaScore.trusted(8.2, 50))
        assertEquals(10.0, DramaScore.trusted(10.0, 500))
    }

    @Test fun tanpaJumlahSuaraSkorPasSepuluhDibuang() {
        assertNull(DramaScore.trusted(10.0, null))
        assertEquals(9.9, DramaScore.trusted(9.9, null))
        assertNull(DramaScore.trusted(null, null))
        assertNull(DramaScore.trusted(0.0, 100))
    }

    @Test fun urutanSkorTertinggiDuluTanpaSkorDiBelakang() {
        val out = DramaScore.rank(listOf("a" to null, "b" to 7.0, "c" to 8.5, "d" to null, "e" to 7.0)) { it.second }
        assertEquals(listOf("c", "b", "e", "a", "d"), out.map { it.first })
    }

    @Test fun idGenreTmdbDipetakan() {
        assertEquals("Animation", DramaScore.tmdbGenre(16))
        assertEquals("Animation", DramaScore.genreToken("16"))
        assertTrue(DramaScore.hasAnimeGenre(listOfNotNull(DramaScore.genreToken("18"), DramaScore.genreToken("16"))))
        assertNull(DramaScore.genreToken("999999"))
        assertNull(DramaScore.genreToken("  "))
        assertEquals("Drama", DramaScore.genreToken(" Drama "))
    }

    @Test fun teksGenreDipecah() {
        assertEquals(listOf("Drama", "Animation"), DramaScore.splitGenres("Drama, 16"))
        assertEquals(listOf("Crime", "Mystery"), DramaScore.splitGenres("Crime|Mystery"))
        assertTrue(DramaScore.splitGenres("").isEmpty())
    }
}
