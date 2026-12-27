package com.ninonime.app.data.source.drama

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Urutan katalog (Tap2Play → IDLIX) dan server pemutar (MovieBox selalu pertama) di Drama & Film. */
class DramaPriorityTest {
    private data class S(val name: String, val web: Boolean = false)
    private fun order(vararg s: S) = DramaPriority.order(s.toList(), { it.name }, { it.web }).map { it.name + if (it.web) " Web" else "" }

    // ---------------------------------------------------------------- katalog
    private suspend fun catalog(ms: Long = 1_000, backup: suspend () -> List<String> = { listOf("idlix") }, tp: suspend () -> List<String>) =
        DramaPriority.catalog(ms, { it.isEmpty() }, tp, backup)

    @Test fun catalogOrder() = assertEquals(listOf(DramaProvider.TAP2PLAY, DramaProvider.IDLIX), DramaPriority.CATALOG)

    @Test fun tap2PlayWinsAndIdlixIsNotAsked() = runBlocking {
        var asked = false
        assertEquals(listOf("tp"), catalog(backup = { asked = true; listOf("idlix") }) { listOf("tp") })
        assertFalse(asked, "IDLIX hanya boleh dipanggil saat Tap2Play bermasalah")
    }

    @Test fun idlixWhenTap2PlayEmptyFailsOrTimesOut() = runBlocking {
        assertEquals(listOf("idlix"), catalog { emptyList() })
        assertEquals(listOf("idlix"), catalog { throw IllegalStateException("HTTP 503") })
        val t0 = System.nanoTime()
        assertEquals(listOf("idlix"), catalog(ms = 80) { delay(10_000); listOf("tp") })
        assertTrue((System.nanoTime() - t0) / 1_000_000 < 3_000, "tidak menunggu Tap2Play sampai selesai")
    }

    @Test fun idlixErrorReachesCallerWhenBothFail() = runBlocking<Unit> {
        assertEquals("idlix", assertFailsWith<IllegalStateException> { catalog(backup = { throw IllegalStateException("idlix") }) { emptyList() } }.message)
    }

    @Test fun leavingTheScreenDoesNotStartIdlix() = runBlocking {
        var asked = false
        val started = CompletableDeferred<Unit>()
        val job = async { catalog(ms = 60_000, backup = { asked = true; emptyList() }) { started.complete(Unit); awaitCancellation() } }
        started.await(); job.cancelAndJoin()
        assertFalse(asked)
    }

    // ---------------------------------------------------------------- urutan server
    @Test fun movieBoxFirstThenCleanOrder() {
        assertEquals(DramaProvider.MOVIEBOX, DramaPriority.STREAMS.first())
        assertEquals(
            listOf("NinoNime 1", "NinoNime Play · Vip", "NinoNime Play · KeepFast", "NinoNime DK", "NinoNime VIP", "NinoNime 2", "NinoNime HD"),
            order(S("NinoNime HD"), S("NinoNime 2"), S("NinoNime VIP"), S("NinoNime DK"), S("NinoNime Play · Vip"), S("NinoNime Play · KeepFast"), S("NinoNime 1")),
        )
    }

    @Test fun directBeforeWebAndUnknownLast() {
        assertEquals(
            listOf("NinoNime 1", "NinoNime HD", "Lain", "NinoNime Play (Web) Web", "NinoNime 2 Web"),
            order(S("NinoNime 2", true), S("Lain"), S("NinoNime Play (Web)", true), S("NinoNime HD"), S("NinoNime 1")),
        )
    }

    @Test fun similarNamesAreNotMovieBox() {
        assertEquals(0, DramaPriority.rank("NinoNime 1 (HLS)"))
        assertEquals(DramaPriority.STREAMS.size, DramaPriority.rank("NinoNime 10"))
    }

    @Test fun movieBoxKeys() {
        assertTrue(DramaPriority.isMovieBoxKey("mbaudio|a|1|b|2|1|3|0"))
        assertFalse(DramaPriority.isMovieBoxKey("tp|tv|1399|1|1"))
        assertFalse(DramaPriority.isMovieBoxKey("movie|dune|12|1"))
    }

    // ---------------------------------------------------------------- server pertama
    private suspend fun first(wait: Long = 1_000, grace: Long = 60, movieBox: suspend () -> List<String>, own: suspend () -> List<String>) =
        DramaPriority.firstStreams(wait, grace, movieBox, own)

    @Test fun movieBoxLeadsEvenWhenSlower() = runBlocking {
        assertEquals(listOf("mb", "tp"), first(movieBox = { delay(60); listOf("mb") }, own = { listOf("tp") }))
    }

    @Test fun slowOwnServerDoesNotHoldMovieBox() = runBlocking {
        val t0 = System.nanoTime()
        assertEquals(listOf("mb"), first(movieBox = { listOf("mb") }, own = { delay(10_000); listOf("tp") }))
        assertTrue((System.nanoTime() - t0) / 1_000_000 < 3_000)
    }

    @Test fun ownServerWhenMovieBoxMissing() = runBlocking {
        assertEquals(listOf("tp"), first(movieBox = { emptyList() }, own = { delay(120); listOf("tp") }))
        assertEquals(listOf("tp"), first(movieBox = { throw IllegalStateException("HTTP 403") }, own = { listOf("tp") }))
        assertEquals(listOf("tp"), first(wait = 60, movieBox = { delay(10_000); listOf("mb") }, own = { listOf("tp") }))
    }

    @Test fun ownErrorOnlyMattersWithoutMovieBox() = runBlocking<Unit> {
        assertEquals(listOf("mb"), first(movieBox = { listOf("mb") }, own = { throw IllegalStateException("tp") }))
        assertEquals("tp", assertFailsWith<IllegalStateException> { first(movieBox = { emptyList() }, own = { throw IllegalStateException("tp") }) }.message)
    }

    @Test fun strangerCancellationIsJustAFailure() = runBlocking {
        assertNull(DramaPriority.quiet<String> { throw CancellationException("pekerjaan lain") })
        yield()      // pemanggilnya sendiri tidak ikut batal
    }

    // ---------------------------------------------------------------- MovieBox untuk judul dari sumber lain
    private fun cand(title: String, year: Int?, movie: Boolean = false) = MbCandidate(title, title, year, movie, true)

    @Test fun strictMatchRejectsLookalikes() {
        assertTrue(MovieBoxMatch.strict(cand("Blue Eye Samurai", 2023), "Blue Eye Samurai", 2023, false))
        assertFalse(MovieBoxMatch.strict(cand("Blue Eye Samurai", 2023), "Blue Eye", 2023, false))
        assertFalse(MovieBoxMatch.strict(cand("Taxi Driver", 1976, movie = true), "Taxi Driver", 2021, false))
        assertFalse(MovieBoxMatch.strict(cand("Taxi Driver", 2021, movie = true), "Taxi Driver", 2021, false))
        assertFalse(MovieBoxMatch.strict(cand("", null), "", null, false))
    }

    @Test fun seasonInTitleIsNotMistakenForSeasonOne() {
        assertEquals("Taxi Driver" to 3, MovieBoxMatch.splitSeason("Taxi Driver Season 3", 0))
        assertEquals("Taxi Driver" to 2, MovieBoxMatch.splitSeason("Taxi Driver (Season 2)", 0))
        assertEquals("Taxi Driver" to 1, MovieBoxMatch.splitSeason("Taxi Driver: Season 3", 1))
        assertEquals("Open Season 2 Lives" to 0, MovieBoxMatch.splitSeason("Open Season 2 Lives", 0))
        assertEquals("Season 2" to 0, MovieBoxMatch.splitSeason("Season 2", 0))
    }
}
