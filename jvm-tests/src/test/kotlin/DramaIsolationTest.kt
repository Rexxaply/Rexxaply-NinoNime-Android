package com.ninonime.app.data

import com.ninonime.app.data.source.GenreLogic
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Isolasi kategori DRAMA: terpisah dari Anime/Donghua dan tidak pernah bercampur dengan 18+ (MATURE). */
class DramaIsolationTest {
    @Test fun enum_urutanLamaTerjaga() {
        assertEquals(listOf("ANIME", "DONGHUA", "MATURE", "DRAMA"), ContentCategory.values().map { it.name })
    }

    @Test fun drama_bukanMature_dan_sebaliknya() {
        assertNotEquals(ContentCategory.DRAMA, ContentCategory.MATURE)
        assertTrue(ContentCategory.DRAMA.name in SyncRules.CATEGORIES)
        assertTrue(ContentCategory.MATURE.name !in SyncRules.CATEGORIES)
    }

    @Test fun genreDrama_terpisah() {
        val d = GenreLogic.listFor("drama")
        assertTrue(d.isNotEmpty())
        assertNotEquals(GenreLogic.listFor("anime"), d)
        assertNotEquals(GenreLogic.listFor("donghua"), d)
    }

    private fun row(id: Int, cat: String, ep: Int = 1, at: Long = 1000, eps: Set<Int> = emptySet()) =
        SyncRow(id, cat, "drama", "slug", "Judul", "https://x/c.jpg", ep, 5_000, 60_000, at, eps)

    @Test fun sync_dramaDiterima_mature_ditolak_kategoriAsingDitolak() {
        assertNotNull(SyncRules.clean(row(1, "DRAMA", 2005)))
        assertNull(SyncRules.clean(row(2, "MATURE")))
        assertNull(SyncRules.clean(row(3, "MOVIE")))
        assertNull(SyncRules.clean(row(0, "DRAMA")))
    }

    @Test fun sync_kodeSeasonMuatDiBatas() {
        val r = SyncRules.clean(row(1, "DRAMA", ep = 99_999, eps = setOf(1001, 2005, 99_999, 100_000)))!!
        assertEquals(99_999, r.episode)
        assertEquals(setOf(1001, 2005, 99_999), r.eps)          // 100000 melewati batas capEps
    }

    @Test fun sync_gabung_epsDramaDigabung() {
        val local = listOf(row(1, "DRAMA", 1002, at = 2000, eps = setOf(1001, 1002)))
        val remote = listOf(row(1, "DRAMA", 2001, at = 1000, eps = setOf(2001)))
        val m = SyncRules.merge(local, remote, emptyMap())
        assertEquals(1, m.rows.size)
        assertEquals(1002, m.rows[0].episode)                   // yang `at`-nya lebih baru menang
        assertEquals(setOf(1001, 1002, 2001), m.rows[0].eps)    // tonton selalu digabung
        assertTrue(1 in m.repush)                               // server belum punya 1001/1002
    }

    @Test fun sync_gabung_barisMatureDariServerDibuang() {
        val m = SyncRules.merge(emptyList(), listOf(row(5, "MATURE"), row(6, "DRAMA")), emptyMap())
        assertEquals(listOf(6), m.rows.map { it.animeId })
    }

    @Test fun sync_hapusDariServer_dramaIkutTerhapus() {
        val local = listOf(row(1, "DRAMA", at = 1000))
        val m = SyncRules.merge(local, listOf(row(1, "DRAMA", at = 2000).copy(deleted = true)), emptyMap())
        assertTrue(m.rows.isEmpty()); assertEquals(setOf(1), m.removed)
    }
}

/** Genre Drama: daftar bawaan Genre Pilihan Hub. */
class DramaGenreTest {
    @Test fun adventureAda_danTanpaGenreDewasa() {
        val names = GenreLogic.listFor("drama").map { it.first }
        assertTrue("adventure" in names)
        assertTrue(names.none { GenreLogic.isAdult(it) })
        assertEquals(names.size, names.toSet().size)
    }
}
