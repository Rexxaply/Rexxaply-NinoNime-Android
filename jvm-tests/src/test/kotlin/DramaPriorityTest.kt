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

/** Urutan katalog (IDLIX → Tap2Play) dan server pemutar (MovieBox selalu pertama) di Drama & Film. */
class DramaPriorityTest {
    private data class S(val name: String, val web: Boolean = false)
    private fun order(vararg s: S) = DramaPriority.order(s.toList(), { it.name }, { it.web }).map { it.name + if (it.web) " Web" else "" }

    // ---------------------------------------------------------------- katalog
    private suspend fun catalog(ms: Long = 1_000, tp: suspend () -> List<String> = { listOf("tp") }, idlix: suspend () -> List<String>) =
        DramaPriority.catalog(ms, { it.isEmpty() }, idlix, tp)

    @Test fun catalogOrder() = assertEquals(listOf(DramaProvider.IDLIX, DramaProvider.TAP2PLAY), DramaPriority.CATALOG)

    @Test fun catalogOrderDoesNotChangeServers() {
        assertEquals(
            listOf(
                DramaProvider.MOVIEBOX, DramaProvider.TAP2PLAY, DramaProvider.KISSKH, DramaProvider.VIP, DramaProvider.VIP_SERIES,
                DramaProvider.IDLIX, DramaProvider.BLURAY,
            ), DramaPriority.STREAMS,
        )
    }

    @Test fun idlixWinsAndTap2PlayDoesNotReplaceIt() = runBlocking {
        var asked = false
        assertEquals(listOf("idlix"), catalog(tp = { asked = true; listOf("tp") }) { listOf("idlix") })
        assertFalse(asked)
    }

    @Test fun tap2PlayWhenIdlixEmptyFailsOrTimesOut() = runBlocking {
        assertEquals(listOf("tp"), catalog { emptyList() })
        assertEquals(listOf("tp"), catalog { throw IllegalStateException("HTTP 503") })
        val t0 = System.nanoTime()
        assertEquals(listOf("tp"), catalog(ms = 80) { delay(10_000); listOf("idlix") })
        assertTrue((System.nanoTime() - t0) / 1_000_000 < 3_000, "tidak menunggu IDLIX sampai selesai")
    }

    @Test fun tap2PlayErrorReachesCallerWhenBothFail() = runBlocking<Unit> {
        assertEquals("tp", assertFailsWith<IllegalStateException> { catalog(tp = { throw IllegalStateException("tp") }) { emptyList() } }.message)
    }

    @Test fun leavingTheScreenDoesNotStartTap2Play() = runBlocking {
        var asked = false
        val started = CompletableDeferred<Unit>()
        val job = async { catalog(ms = 60_000, tp = { asked = true; emptyList() }) { started.complete(Unit); awaitCancellation() } }
        started.await(); job.cancelAndJoin()
        assertFalse(asked)
    }

    // ---------------------------------------------------------------- pelengkap
    private suspend fun both(ms: Long = 1_000, grace: Long = 80, idlix: suspend () -> List<String>, tp: suspend () -> List<String>) =
        DramaPriority.complemented(ms, grace, { it.isEmpty() }, idlix, tp) { a, b -> a + (b - a.toSet()) }

    @Test fun tap2PlayFillsInBehindIdlix() = runBlocking {
        assertEquals(listOf("a", "b", "c"), both(idlix = { delay(30); listOf("a", "b") }, tp = { listOf("c", "b") }))
    }

    @Test fun troubledComplementNeverHurtsIdlix() = runBlocking {
        assertEquals(listOf("a"), both(idlix = { listOf("a") }, tp = { throw IllegalStateException("HTTP 403") }))
        assertEquals(listOf("a"), both(idlix = { listOf("a") }, tp = { emptyList() }))
        val t0 = System.nanoTime()
        assertEquals(listOf("a"), both(idlix = { listOf("a") }, tp = { delay(10_000); listOf("b") }))
        assertTrue((System.nanoTime() - t0) / 1_000_000 < 3_000, "pelengkap yang lambat tidak menahan daftar")
    }

    @Test fun complementReplacesTroubledIdlixAndIsAskedOnce() = runBlocking {
        var asked = 0
        val tp: suspend () -> List<String> = { asked++; delay(120); listOf("tp") }          // lebih lambat dari grace: tetap ditunggu
        assertEquals(listOf("tp"), both(idlix = { emptyList() }, tp = tp))
        assertEquals(listOf("tp"), both(idlix = { throw IllegalStateException("idlix") }, tp = tp))
        assertEquals(listOf("tp"), both(ms = 60, idlix = { delay(10_000); listOf("a") }, tp = tp))
        assertEquals(3, asked)
        assertEquals("tp", assertFailsWith<IllegalStateException> { both(idlix = { emptyList() }, tp = { throw IllegalStateException("tp") }) }.message)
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

    // ---------------------------------------------------------------- server web cadangan Tap2Play
    private fun clean(vararg s: S) = DramaPriority.dropSpareWeb(s.toList(), { it.name }, { it.web }).map { it.name }

    @Test fun tap2PlayWebIsDroppedWhenAnyDirectExists() {
        val web = arrayOf(S("NinoNime Play (Web) · Vip", true), S("NinoNime Play (Web) · Keepfast", true))
        for (direct in listOf("NinoNime 1", "NinoNime DK", "NinoNime VIP", "NinoNime 2", "NinoNime HD", "NinoNime Play · Vip"))
            assertEquals(listOf(direct), clean(*web, S(direct)))
    }

    @Test fun tap2PlayWebStaysWithoutDirect() {
        assertEquals(
            listOf("NinoNime Play (Web) · Vip", "NinoNime 2"),
            clean(S("NinoNime Play (Web) · Vip", true), S("NinoNime 2", true)),
        )
        assertEquals(emptyList(), clean())
    }

    @Test fun otherWebServersAreKept() =
        assertEquals(listOf("NinoNime 1", "NinoNime 2"), clean(S("NinoNime 1"), S("NinoNime 2", true), S("NinoNime Play (Web) · Vip", true)))
}
