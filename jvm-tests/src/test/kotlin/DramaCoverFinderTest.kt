package com.ninonime.app.data.source.drama

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Sampul Drama & Film yang kosong atau gagal dimuat dipinjam dari sumber lain, tanpa permintaan berulang. */
class DramaCoverFinderTest {
    private val asked = ArrayList<DramaProvider>()
    private var time = 1_000_000L
    private val want = CoverWant("Queen of Tears", year = 2024, movie = false)
    private fun hit(p: DramaProvider, title: String = "Queen of Tears", year: Int? = 2024, movie: Boolean = false) =
        CoverHit(title, "", year, movie, "https://$p.test/a.jpg")

    /** Sumber yang tidak disebut di [answers] menjawab kosong. */
    private fun finder(vararg answers: Pair<DramaProvider, suspend () -> List<CoverHit>>): DramaCoverFinder {
        val map = answers.toMap()
        return DramaCoverFinder(DramaPriority.COVERS.map { p ->
            val fn: suspend (CoverWant) -> List<CoverHit> = { asked += p; map[p]?.invoke().orEmpty() }
            p to fn
        }, timeoutMs = 80, now = { time })
    }

    @Test fun sourceOrder() = assertEquals(
        listOf(DramaProvider.IDLIX, DramaProvider.TAP2PLAY, DramaProvider.MOVIEBOX, DramaProvider.KISSKH, DramaProvider.VIP, DramaProvider.VIP_SERIES),
        DramaPriority.COVERS,
    )

    @Test fun stopsAtFirstMatchAndSkipsOwnSource() = runBlocking {
        val f = finder(DramaProvider.IDLIX to { listOf(hit(DramaProvider.IDLIX)) }, DramaProvider.TAP2PLAY to { listOf(hit(DramaProvider.TAP2PLAY)) })
        assertEquals("https://TAP2PLAY.test/a.jpg", f.find(want, skip = DramaProvider.IDLIX))
        assertEquals(listOf(DramaProvider.TAP2PLAY), asked)
    }

    @Test fun everySourceBacksUpTheOthers() = runBlocking {
        for (p in DramaPriority.COVERS) {
            val w = want.copy(movie = p == DramaProvider.VIP)
            assertEquals("https://$p.test/a.jpg", finder(p to { listOf(hit(p, movie = w.movie!!)) }).find(w), "$p")
        }
    }

    @Test fun answersAreRemembered() = runBlocking {
        val f = finder(DramaProvider.MOVIEBOX to { listOf(hit(DramaProvider.MOVIEBOX)) })
        repeat(5) { assertEquals("https://MOVIEBOX.test/a.jpg", f.find(want)) }
        assertEquals(3, asked.size)
        asked.clear()
        val none = finder()
        repeat(5) { assertNull(none.find(want)) }
        assertEquals(5, asked.size, "'tidak ada' juga diingat; VIP film dilewati untuk seri")
        time += DramaCoverFinder.KEEP_MS
        none.find(want)
        assertEquals(10, asked.size)
    }

    @Test fun brokenReplacementMovesToNextSource() = runBlocking {
        val f = finder(DramaProvider.TAP2PLAY to { listOf(hit(DramaProvider.TAP2PLAY)) }, DramaProvider.KISSKH to { listOf(hit(DramaProvider.KISSKH)) })
        val a = f.find(want)!!
        f.markDead(a)
        assertEquals("https://KISSKH.test/a.jpg", f.find(want))
        assertEquals(1, asked.count { it == DramaProvider.TAP2PLAY })
        f.markDead("https://KISSKH.test/a.jpg")
        assertNull(f.find(want))
    }

    @Test fun failingSourceIsSkippedThenRested() = runBlocking {
        val f = finder(
            DramaProvider.IDLIX to { throw IllegalStateException("HTTP 403") },
            DramaProvider.TAP2PLAY to { delay(5_000); emptyList() },
            DramaProvider.MOVIEBOX to { listOf(hit(DramaProvider.MOVIEBOX), hit(DramaProvider.MOVIEBOX, "My Demon", 2023)) },
        )
        assertEquals("https://MOVIEBOX.test/a.jpg", f.find(want))
        asked.clear()
        f.find(CoverWant("My Demon", year = 2023, movie = false))
        assertEquals(listOf(DramaProvider.MOVIEBOX), asked, "sumber yang baru galat tidak ditembak lagi untuk judul berikutnya")
        time += DramaCoverFinder.REST_MS; asked.clear()
        f.find(CoverWant("Judul Lain", year = 2020, movie = false))
        assertTrue(DramaProvider.IDLIX in asked)
    }

    @Test fun emptyAnswersWhileOthersFailAreKeptShorter() = runBlocking {
        val f = finder(DramaProvider.TAP2PLAY to { throw IllegalStateException("offline") })
        assertNull(f.find(want))
        time += DramaCoverFinder.DOUBT_MS; asked.clear()
        f.find(want)
        assertTrue(DramaProvider.MOVIEBOX in asked)
    }

    @Test fun onlySameTitleIsAccepted() {
        fun ok(w: CoverWant, h: CoverHit) = DramaCoverFinder.score(w, h) > 0
        val p = DramaProvider.IDLIX
        assertTrue(ok(want, hit(p, "Queen of Tears (2024)")))
        assertTrue(ok(want, hit(p, year = 2025)))
        assertTrue(ok(CoverWant("Queen of Tears"), hit(p)), "Riwayat tidak menyimpan tahun dan jenis")
        assertTrue(!ok(want, hit(p, year = 2010)), "remake")
        assertTrue(!ok(want, hit(p, year = null, movie = true)))
        assertTrue(!ok(want, hit(p, "Queen of Tears Special", year = 2023)))
        assertTrue(ok(want, hit(p, "Queen of Tears Special")))
        assertTrue(!ok(want, hit(p).copy(cover = "")))
        assertEquals("", CoverWant("  ").key)
    }
}
