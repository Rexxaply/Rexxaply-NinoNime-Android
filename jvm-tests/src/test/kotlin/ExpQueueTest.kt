import com.ninonime.app.data.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.IOException
import kotlin.test.*

/** Server tiruan dengan aturan yang sama seperti supabase/nn-exp-offline.sql dan nn_episode_done (yang dibutuhkan uji ini). */
private class FakeServer : ExpApi {
    var online = false; var installed = true; var loseReply = false
    var calls = 0
    private val ids = HashSet<String>()
    val minutes = ArrayList<Pair<ExpEpisode, Long>>()
    val finished = ArrayList<ExpEpisode>()
    var exp = 0

    override suspend fun minutes(items: List<ExpMinutes>, now: Long): Int {
        calls++
        if (!online) throw IOException("offline")
        if (!installed) throw SyncBackoff(3_600_000L)
        var got = 0
        for (m in items) if (ids.add(m.id)) for (t in m.at) { minutes += m.what to t; if (minutes.size <= 90) got += 5 }
        exp += got
        if (loseReply) { loseReply = false; throw IOException("balasan hilang") }
        return got
    }
    override suspend fun done(d: ExpDone): ExpGain {
        if (!online) throw IOException("offline")
        if (minutes.count { it.first.same(d.what) } * 60 < d.durSec * 0.7 || finished.any { it.same(d.what) }) return ExpGain()
        finished += d.what; exp += 10
        return ExpGain(10, 5)
    }
}
private class Mem : ExpStore { var s: String? = null; override fun load() = s; override fun save(s: String) { this.s = s } }

class ExpQueueTest {
    private var clock = 1_800_000_000L
    private var n = 0
    private val mem = Mem(); private val server = FakeServer()
    private fun open() = ExpQueue(mem, server, { clock }, { "paket-${n++}" })
    private val eps1 = ExpEpisode(21, 1, "Judul \"A\"", "https://x/y.jpg", "Action,Drama")
    private val eps2 = ExpEpisode(21, 2, "Judul \"A\"")
    private fun ExpQueue.watch(e: ExpEpisode, min: Int) = repeat(min) { clock += 60; addMinute(e) }

    @Test fun `offline sampai tersinkron dan antrean bersih`() = runBlocking {
        var q = open()
        q.watch(eps1, 20); assertTrue(q.addDone(eps1, 1440, 1300))
        assertEquals(ExpGain(), q.flush())                       // masih offline
        assertEquals(21, q.size); assertEquals(0, server.exp)
        q = open()                                               // aplikasi ditutup lalu dibuka lagi
        assertEquals(21, q.size)
        server.online = true
        assertEquals(ExpGain(110, 5), q.flush())                 // 20 menit x 5 + selesai 10
        assertEquals(0, q.size); assertEquals(0, open().size)
        assertEquals(eps1, server.minutes.first().first)         // judul, sampul, genre utuh setelah disimpan
    }

    @Test fun `menit dan selesai yang sama tidak dobel`() = runBlocking {
        val q = open()
        clock += 60
        assertTrue(q.addMinute(eps1)); assertFalse(q.addMinute(eps1)); assertFalse(q.addMinute(eps1, clock + 49)); assertFalse(q.addMinute(eps2, clock - 10))
        assertTrue(q.addMinute(eps1, clock + 60))
        assertTrue(q.addDone(eps1, 100, 90)); assertFalse(q.addDone(eps1, 100, 95)); assertTrue(q.addDone(eps2, 100, 90))
        assertEquals(4, q.size)
        server.online = true; q.flush()
        assertEquals(2, server.minutes.size); assertEquals(listOf(eps1), server.finished)
    }

    @Test fun `balasan hilang lalu dikirim ulang tetap dihitung sekali`() = runBlocking {
        val q = open()
        q.watch(eps1, 5); server.online = true; server.loseReply = true
        q.flush(); assertEquals(5, q.size)                       // HP tidak tahu server sudah menerima
        q.watch(eps1, 1)                                         // menit baru tidak boleh menumpang paket yang sudah pernah dikirim
        val again = open(); again.flush()
        assertEquals(6, server.minutes.size); assertEquals(30, server.exp); assertEquals(0, again.size)
        again.flush(); assertEquals(30, server.exp)
    }

    @Test fun `sinkron bersamaan tidak mengirim dua kali`() = runBlocking {
        val q = open(); q.watch(eps1, 3); server.online = true
        kotlinx.coroutines.coroutineScope { repeat(5) { launch(kotlinx.coroutines.Dispatchers.Default) { q.flush() } } }
        assertEquals(1, server.calls); assertEquals(15, server.exp)
    }

    @Test fun `selesai menunggu menitnya sampai dulu`() = runBlocking {
        val q = open(); q.watch(eps1, 20); q.addDone(eps1, 1440, 1300)
        assertTrue(q.waiting(eps1)); assertFalse(q.waiting(eps2))
        server.online = true; q.flush()
        assertEquals(listOf(eps1), server.finished); assertFalse(q.waiting(eps1))
    }

    @Test fun `fungsi server belum dipasang antrean ditahan dan tidak hilang`() = runBlocking {
        val q = open(); q.watch(eps1, 4); server.online = true; server.installed = false
        q.flush(); q.flush()
        assertEquals(1, server.calls); assertTrue(q.paused); assertEquals(4, q.size)
        server.installed = true; clock += 3_601
        assertFalse(q.paused); assertEquals(20, q.flush().exp); assertEquals(0, q.size)
    }

    @Test fun `lebih dari tujuh hari dibuang`() = runBlocking {
        val q = open(); q.watch(eps1, 3); q.addDone(eps1, 100, 90)
        clock += ExpQueue.MAX_AGE + 1; server.online = true
        assertEquals(ExpGain(), q.flush()); assertEquals(0, q.size); assertEquals(0, server.minutes.size)
    }

    @Test fun `maraton panjang terkirim semua`() = runBlocking {
        val q = open(); q.watch(eps1, 450); repeat(30) { q.watch(ExpEpisode(100 + it, 1), 2) }
        server.online = true; q.flush()
        assertEquals(510, server.minutes.size); assertEquals(450, server.exp)      // batas 90 menit = 450 EXP
        assertEquals(510, server.minutes.map { it.second }.toSet().size); assertEquals(0, q.size)
    }

    @Test fun `isi rusak tidak membuat aplikasi gagal`() { mem.s = "{rusak"; assertEquals(0, open().size); mem.s = "{\"m\":[1,{}],\"d\":3}"; assertEquals(0, open().size) }

    @Test fun `galat yang dicoba lagi`() {
        listOf(0, 401, 403, 408, 429, 500, 503, 520).forEach { assertTrue(ExpQueue.retryable(it), "$it") }
        listOf(400, 404, 409, 422).forEach { assertFalse(ExpQueue.retryable(it), "$it") }
    }
}
