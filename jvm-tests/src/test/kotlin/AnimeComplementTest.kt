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
}
