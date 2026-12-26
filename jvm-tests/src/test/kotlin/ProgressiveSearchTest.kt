import com.ninonime.app.data.source.AnimeMerge
import com.ninonime.app.data.source.ProgressiveSearch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProgressiveSearchTest {
    private class Card(val title: String, val from: String) { override fun toString() = "$title@$from" }

    private fun ok(ms: Long, from: String, vararg t: String, next: Boolean = false): suspend () -> Pair<List<Card>, Boolean> = { delay(ms); t.map { Card(it, from) } to next }
    private fun fail(ms: Long, msg: String): suspend () -> Pair<List<Card>, Boolean> = { delay(ms); throw java.io.IOException(msg) }
    private fun run(vararg s: suspend () -> Pair<List<Card>, Boolean>, wait: Long = 300, empty: Long = 600, max: Long = 1_200) =
        ProgressiveSearch.run(s.toList(), wait, empty, max) { l -> l.reduceOrNull { a, b -> AnimeMerge.merge(a, b, { it.title }, { "TV" }) }.orEmpty() }
    private fun ms(from: Long) = (System.nanoTime() - from) / 1_000_000

    @Test fun fastestSourceShowsFirst() = runBlocking<Unit> {
        val t = System.nanoTime()
        val s = run(ok(2_000, "utama", "Azur Lane"), ok(30, "cepat", "Azur Lane"), wait = 3_000, empty = 5_000, max = 6_000).first()
        assertTrue(ms(t) < 1_000, "hasil pertama tidak menunggu sumber lambat")
        assertEquals("[Azur Lane@cepat]", s.items.toString()); assertFalse(s.settled); assertFalse(s.complete)
    }

    @Test fun laterResultsMergeAndThePrimaryCardWins() = runBlocking<Unit> {
        val l = run(ok(150, "utama", "Azur Lane", next = true), ok(20, "a", "Azur Lane Sub Indo", "Azur Lane: Bisoku Zenshin!"), ok(80, "b", "Azur Lane", "Azur Promilia")).toList()
        assertEquals(3, l.size)
        assertEquals("[Azur Lane Sub Indo@a, Azur Lane: Bisoku Zenshin!@a]", l[0].items.toString())
        assertEquals("[Azur Lane@utama, Azur Lane: Bisoku Zenshin!@a, Azur Promilia@b]", l.last().items.toString())
        assertTrue(l.last().settled && l.last().complete && l.last().next)
        assertEquals(listOf(false, false, true), l.map { it.settled })
    }

    @Test fun deadSourceDoesNotHoldTheSpinner() = runBlocking<Unit> {
        val t = System.nanoTime()
        val s = run(ok(20, "utama", "A"), ok(60_000, "mati", "B")).first { it.settled }
        assertTrue(ms(t) in 250..900, "tanda memuat hilang di batas waktu, bukan saat sumber mati selesai: ${ms(t)} ms")
        assertEquals("[A@utama]", s.items.toString())
        val all = run(ok(20, "utama", "A"), ok(60_000, "mati", "B")).toList()
        assertTrue(all.last().settled); assertFalse(all.last().complete, "hasil yang tidak lengkap tidak disimpan")
    }

    @Test fun lateAnswerStillJoinsAfterTheSpinnerIsGone() = runBlocking<Unit> {
        val l = run(ok(700, "utama", "A"), ok(20, "a", "B")).toList()
        assertTrue(l.any { it.settled && it.items.toString() == "[B@a]" })
        assertEquals("[A@utama, B@a]", l.last().items.toString()); assertTrue(l.last().complete)
    }

    @Test fun emptyIsOnlyDeclaredWhenEnoughSourcesAnswered() = runBlocking<Unit> {
        // semua cepat menjawab kosong: langsung beres
        val a = run(ok(10, "utama"), ok(20, "a")).toList(); assertEquals(1, a.size); assertTrue(a[0].settled && a[0].items.isEmpty())
        // satu dari tiga menjawab kosong: belum boleh menyatakan tidak ada; hasil yang datang belakangan tetap tampil
        val b = run(ok(900, "utama", "A"), ok(20, "a"), ok(60_000, "mati")).toList()
        assertTrue(b.none { it.items.isEmpty() }); assertEquals("[A@utama]", b.last().items.toString())
        // dua dari tiga kosong: dinyatakan kosong di batasnya walau satu sumber mati
        val t = System.nanoTime(); val c = run(ok(10, "utama"), ok(20, "a"), ok(60_000, "mati")).first()
        assertTrue(c.settled && c.items.isEmpty()); assertTrue(ms(t) in 500..1_100, "${ms(t)} ms")
    }

    @Test fun failuresAreHiddenUnlessEverySourceFails() = runBlocking<Unit> {
        val l = run(fail(10, "utama 403"), ok(40, "a", "A", next = true)).toList()
        assertEquals("[A@a]", l.last().items.toString()); assertTrue(l.last().next); assertFalse(l.last().complete)
        assertEquals("utama 403", assertFailsWith<java.io.IOException> { run(fail(40, "utama 403"), fail(10, "a mati")).toList() }.message)
        assertFailsWith<java.io.IOException> { run(ok(60_000, "utama", "A"), max = 700).toList() }
    }

    @Test fun leavingCancelsTheRest() = runBlocking<Unit> {
        var finished = false
        run(ok(10, "utama", "A"), { delay(400); finished = true; emptyList<Card>() to false }).first()
        delay(700); assertFalse(finished)
    }

    @Test fun memoryExpiresAndDropsTheOldest() {
        var now = 0L
        val m = ProgressiveSearch.Memory<String>(2, 100) { now }
        m.put("a", "1"); m.put("b", "2"); assertEquals("1", m.get("a"))
        m.put("c", "3"); assertNull(m.get("b")); assertEquals("1", m.get("a"))
        now = 101; assertNull(m.get("a")); assertNull(m.get("c"))
    }
}
