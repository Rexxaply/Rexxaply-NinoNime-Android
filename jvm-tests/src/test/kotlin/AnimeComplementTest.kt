import com.ninonime.app.data.source.AnimeComplement
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AnimeComplementTest {
    private fun ok(vararg t: String, next: Boolean = true): suspend () -> Pair<List<String>, Boolean> = { t.toList() to next }
    private fun fail(msg: String): suspend () -> Pair<List<String>, Boolean> = { throw java.io.IOException(msg) }
    private suspend fun run(use: Boolean, p: suspend () -> Pair<List<String>, Boolean>, c: suspend () -> Pair<List<String>, Boolean>, grace: Long = 200, fb: Long = 400) =
        AnimeComplement.combine(use, p, c, { it }, { "TV" }, grace, fb)

    @Test fun mergesAndDedupes() = runBlocking<Unit> {
        val r = run(true, ok("Fool Night", "Black Clover Season 2", next = false), ok("FOOL NIGHT Sub Indo", "Black Clover S2", "Overgeared", next = true))
        assertEquals(listOf("Fool Night", "Black Clover Season 2", "Overgeared"), r.first)
        assertEquals(false, r.second)          // penanda halaman berikut mengikuti sumber utama
    }

    @Test fun primaryDownUsesComplement() = runBlocking<Unit> {
        val r = run(true, fail("samehadaku down"), ok("Overgeared", next = true))
        assertEquals(listOf("Overgeared"), r.first); assertEquals(true, r.second)
    }

    @Test fun bothDownThrowsPrimaryError() = runBlocking<Unit> {
        val e = assertFailsWith<java.io.IOException> { run(true, fail("samehadaku down"), fail("kuronime down")) }
        assertEquals("samehadaku down", e.message)
    }

    @Test fun complementFailureNeverBreaksPrimary() = runBlocking<Unit> {
        assertEquals(listOf("A"), run(true, ok("A"), fail("kuronime down")).first)
    }

    @Test fun slowComplementIsDroppedAfterGrace() = runBlocking<Unit> {
        val t0 = System.nanoTime()
        val r = run(true, ok("A"), { delay(5_000); listOf("B") to false }, grace = 150)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertEquals(listOf("A"), r.first)
        assertTrue(ms < 1_500, "tidak boleh menunggu pelengkap lambat: $ms ms")
    }

    @Test fun complementNotCalledWhenDisabled() = runBlocking<Unit> {
        var called = false
        val r = run(false, ok("A"), { called = true; listOf("B") to false })
        assertEquals(listOf("A"), r.first); assertEquals(false, called)
        assertFailsWith<java.io.IOException> { run(false, fail("down"), ok("B")) }
    }

    @Test fun customJoinPutsComplementFirstWithoutDedupe() = runBlocking<Unit> {
        val r = AnimeComplement.combineWith(true, ok("Filedon", "Filedon", "Blogger"), ok("NinoNime VIP"), 200, 400) { p, c -> c + p }
        assertEquals(listOf("NinoNime VIP", "Filedon", "Filedon", "Blogger"), r.first)
        // pelengkap gagal / kosong: daftar utama utuh
        assertEquals(listOf("Filedon"), AnimeComplement.combineWith(true, ok("Filedon"), fail("x"), 200, 400) { p, c -> c + p }.first)
        assertEquals(listOf("Filedon"), AnimeComplement.combineWith(true, ok("Filedon"), ok(), 200, 400) { p, c -> c + p }.first)
        // utama gagal: pelengkap menjadi satu-satunya
        assertEquals(listOf("NinoNime VIP"), AnimeComplement.combineWith(true, fail("down"), ok("NinoNime VIP"), 200, 400) { p, c -> c + p }.first)
    }

    @Test fun combineManyKeepsOrderAndDedupesAcrossAllComplements() = runBlocking<Unit> {
        val r = AnimeComplement.combineMany(
            true,
            ok("Frieren", "Solo Leveling", next = false),
            listOf(ok("Frieren Sub Indo", "Kuronime Only"), ok("Solo Leveling", "NinoNime 4 Only"), ok("NinoNime 3 Only")),
            { it }, { "TV" }, graceMs = 200, fallbackWaitMs = 400,
        )
        assertEquals(listOf("Frieren", "Solo Leveling", "Kuronime Only", "NinoNime 4 Only", "NinoNime 3 Only"), r.first)
        assertEquals(false, r.second)
    }

    @Test fun combineManyPartialAndSlowComplementsAreDropped() = runBlocking<Unit> {
        val t0 = System.nanoTime()
        val r = AnimeComplement.combineMany(
            true, ok("A"),
            listOf(ok("B"), { delay(5_000); listOf("C") to false }, fail("nino3 down")),
            { it }, { "TV" }, graceMs = 150, fallbackWaitMs = 400,
        )
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertEquals(listOf("A", "B"), r.first)
        assertTrue(ms < 1_500, "tidak boleh menunggu pelengkap lambat: $ms ms")
    }

    @Test fun combineManyDisabledAndFallback() = runBlocking<Unit> {
        var called = false
        val r = AnimeComplement.combineMany(
            false, ok("A"),
            listOf({ called = true; listOf("B") to false }),
            { it }, { "TV" }, 100, 200,
        )
        assertEquals(listOf("A"), r.first); assertEquals(false, called)
        // utama gagal: pelengkap pertama yang berisi dipakai; penanda halaman mengikutinya
        val r2 = AnimeComplement.combineMany(
            true, fail("samehadaku down"),
            listOf(ok(next = false), ok("B", next = true), fail("nino3 down")),
            { it }, { "TV" }, 100, 400,
        )
        assertEquals(listOf("B"), r2.first); assertEquals(true, r2.second)
        // semua gagal/kosong: galat utama dilempar
        val e = assertFailsWith<java.io.IOException> {
            AnimeComplement.combineMany(true, fail("samehadaku down"), listOf(fail("x"), fail("y")), { it }, { "TV" }, 100, 300)
        }
        assertEquals("samehadaku down", e.message)
    }

    @Test fun combineManyWithCustomJoinSeesSlotsInOrder() = runBlocking<Unit> {
        val r = AnimeComplement.combineManyWith(
            true, ok("Prim"),
            listOf(ok("C1"), ok("C2"), ok("C1")),
            graceMs = 200, fallbackWaitMs = 400,
        ) { p, cs -> p + cs.flatten().distinct() }
        assertEquals(listOf("Prim", "C1", "C2"), r.first)
    }

    @Test fun combineManyOneBlockedSourceKeepsTheRest() = runBlocking<Unit> {
        // NinoNime 4 (403) di antara pelengkap: hasil sumber lain utuh
        val r = AnimeComplement.combineMany(true, ok("A", next = false), listOf(ok("B"), fail("HTTP 403"), ok("C")), { it }, { "TV" }, 200, 400)
        assertEquals(listOf("A", "B", "C") to false, r)
        // sumber utama ikut gagal: lanjutannya ada selama salah satu sumber yang berisi masih punya halaman
        val d = AnimeComplement.combineMany(true, fail("HTTP 403"), listOf(ok("B", next = false), fail("HTTP 403"), ok("C", next = true)), { it }, { "TV" }, 200, 400)
        assertEquals(listOf("B", "C") to true, d)
    }

    @Test fun orElseCallsBackupsOnlyWhenPrimaryFails() = runBlocking<Unit> {
        var called = 0
        val backup: suspend () -> Pair<List<String>, Boolean> = { called++; listOf("B") to true }
        suspend fun go(p: suspend () -> Pair<List<String>, Boolean>, vararg b: suspend () -> Pair<List<String>, Boolean>) =
            AnimeComplement.orElse(p, b.toList(), { it }, { "TV" }, 400)
        assertEquals(listOf("A") to true, go(ok("A"), backup)); assertEquals(0, called)
        assertEquals(emptyList<String>() to false, go(ok(next = false), backup), "kosong bukan gagal"); assertEquals(0, called)
        assertEquals(listOf("B") to true, go(fail("HTTP 403"), fail("putus"), backup)); assertEquals(1, called)
        assertEquals("HTTP 403", assertFailsWith<java.io.IOException> { go(fail("HTTP 403"), fail("putus"), fail("putus")) }.message)
    }
}
