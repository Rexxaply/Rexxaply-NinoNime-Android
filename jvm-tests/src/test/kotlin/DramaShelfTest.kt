package com.ninonime.app.data.source.drama

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Pemetaan kind halaman kategori ↔ rak Hub Drama. */
class DramaShelfTest {
    @Test fun bolakBalik_semuaRak() {
        for (s in DramaShelf.values()) assertEquals(s, DramaShelf.fromKind(s.kind), s.name)
    }

    @Test fun kind_stabil() {
        assertEquals(
            listOf("drama-trending", "drama-jp", "drama-kr", "drama-box", "drama-series", "drama-movies"),
            DramaShelf.values().map { it.kind },
        )
    }

    @Test fun kind_unik() {
        assertEquals(DramaShelf.values().size, DramaShelf.values().map { it.kind }.toSet().size)
    }

    @Test fun hub_bukanRak() {
        assertNull(DramaShelf.fromKind("drama"))
        assertTrue(DramaShelf.isDramaKind("drama"))
    }

    @Test fun kindAsing_ditolak() {
        listOf("", "anime", "donghua", "movie", "end", "genre", "drama-", "drama-xx", "DRAMA-jp", "drama-jp ", "xdrama-jp").forEach {
            assertNull(DramaShelf.fromKind(it), it); assertFalse(DramaShelf.isDramaKind(it), it)
        }
    }

    @Test fun rakFilm() {
        assertEquals(setOf(DramaShelf.BOX_MOVIES, DramaShelf.LATEST_MOVIES), DramaShelf.values().filter { it.moviesOnly }.toSet())
    }

    @Test fun bannerLimaJudul() = assertEquals(5, DramaShelf.BANNER)

    @Test fun kindGenreDanPencarian() {
        assertEquals("drama-genre", DramaShelf.GENRE)
        assertEquals("drama-search", DramaShelf.SEARCH)
        assertTrue(DramaShelf.isQueryKind(DramaShelf.GENRE)); assertTrue(DramaShelf.isQueryKind(DramaShelf.SEARCH))
        assertTrue(DramaShelf.isDramaKind(DramaShelf.GENRE)); assertTrue(DramaShelf.isDramaKind(DramaShelf.SEARCH))
        // bukan rak: tidak boleh dipetakan ke DramaShelf
        assertNull(DramaShelf.fromKind(DramaShelf.GENRE)); assertNull(DramaShelf.fromKind(DramaShelf.SEARCH))
    }

    @Test fun kindRak_bukanKindKueri() {
        DramaShelf.values().forEach { assertFalse(DramaShelf.isQueryKind(it.kind), it.name) }
        assertFalse(DramaShelf.isQueryKind("drama")); assertFalse(DramaShelf.isQueryKind("genre")); assertFalse(DramaShelf.isQueryKind(""))
    }

    @Test fun kindGenreSearch_tidakBentrokDenganKeyRak() {
        val keys = DramaShelf.values().map { it.key }
        assertFalse("genre" in keys); assertFalse("search" in keys)
    }

    @Test fun kindKueriMirip_ditolak() {
        listOf("drama-genres", "drama-search ", "Drama-Genre", "drama_genre", "genre-drama").forEach { assertFalse(DramaShelf.isDramaKind(it), it) }
    }
}
