import com.ninonime.app.data.source.SourceBlock
import com.ninonime.app.data.source.TypeCatalog
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TypeCatalogTest {
    private val asked = java.util.Collections.synchronizedList(ArrayList<String>())
    private fun source(name: String, vararg pages: List<String>): suspend (Int) -> Pair<List<String>, Boolean> = { p -> asked += "$name$p"; pages.getOrNull(p - 1).orEmpty() to (p < pages.size) }
    private fun list(main: suspend (Int) -> Pair<List<String>, Boolean>, vararg rest: suspend (Int) -> Pair<List<String>, Boolean>, wait: Long = 9_000) = TypeCatalog(main, rest.toList(), { it }, { "OVA" }, wait)

    @Test fun `sumber utama yang pendek diteruskan katalog lain`() = runBlocking {
        val c = list(source("a", listOf("Satu", "Dua")), source("b", listOf("Dua", "Tiga"), listOf("Empat")), source("c", listOf("Lima"), listOf("Enam"), listOf("Tujuh")))
        assertEquals(listOf("Satu", "Dua", "Tiga", "Lima") to true, c.page(1)); assertEquals(listOf("Empat", "Enam") to true, c.page(2)); assertEquals(listOf("Tujuh") to false, c.page(3))
        assertEquals("katalog yang habis tidak ditanya lagi", listOf("a1", "b1", "b2", "c1", "c2", "c3"), asked.sorted())
        assertEquals("mulai dari awal lagi", 4, c.page(1).first.size)
    }

    @Test fun `sumber utama yang panjang tidak menunggu siapa pun`() = runBlocking {
        val c = list(source("a", listOf("Satu"), listOf("Dua"), listOf("Tiga")), source("b", listOf("Empat")))
        assertEquals(listOf("Satu") to true, c.page(1)); assertEquals(listOf("Dua") to true, c.page(2)); assertEquals(listOf("a1", "a2"), asked)
        assertEquals(listOf("Tiga", "Empat") to false, c.page(3)); assertEquals(emptyList<String>() to false, c.page(4))
    }

    @Test fun `sumber yang gagal atau lambat tidak menghentikan daftar`() = runBlocking<Unit> {
        var broken = true
        val c = list(source("a", listOf("Satu")), { p -> if (broken) throw IllegalStateException("putus") else listOf("Dua$p") to (p < 2) })
        assertEquals("masih bisa dicoba lagi", listOf("Satu") to true, c.page(1)); assertThrows(IllegalStateException::class.java) { runBlocking { c.page(2) } }
        broken = false; assertEquals(listOf("Dua1") to true, c.page(2)); assertEquals(listOf("Dua2") to false, c.page(3))
        // satu katalog macet: yang lain tetap tampil
        val slow = list(source("a", listOf("Satu")), { delay(5_000); listOf("Telat") to false }, source("b", listOf("Dua")), wait = 100)
        assertEquals(listOf("Satu", "Dua"), slow.page(1).first)
        // sumber utama mati: katalog lain mengambil alih; dua-duanya mati: galat aslinya
        val down = list({ throw IllegalStateException("utama") }, source("b", listOf("Dua"), listOf("Tiga")))
        assertEquals(listOf("Dua") to true, down.page(1)); assertEquals(listOf("Tiga") to false, down.page(2))
        val dead = list({ throw IllegalStateException("utama") }, { throw IllegalStateException("lain") })
        assertEquals("utama", assertThrows(IllegalStateException::class.java) { runBlocking { dead.page(1) } }.message)
    }

    @Test fun `ingatan yang hilang tetap menemukan lanjutannya`() = runBlocking {
        val c = list(source("a", listOf("Satu")), source("b", listOf("Dua"), listOf("Tiga")))
        val r = c.page(3); assertTrue(r.second); assertEquals(listOf("Dua"), r.first); assertFalse(c.page(4).second)
    }

    private class Http(val status: Int) : Exception("Sumber membalas HTTP $status")
    private fun refuses(name: String, status: Int = 403): suspend (Int) -> Pair<List<String>, Boolean> = { p -> asked += "$name$p"; throw Http(status) }
    /** Susunan filter BD: NinoNime 4 yang utama, tiga sumber lain mencari lewat judul. */
    private fun bd(main: suspend (Int) -> Pair<List<String>, Boolean>, vararg rest: suspend (Int) -> Pair<List<String>, Boolean>) =
        TypeCatalog(main, rest.toList(), { it }, { "BD" }, 9_000) { SourceBlock.isBlocked((it as? Http)?.status ?: 0) }

    @Test fun `filter BD tetap berisi saat NinoNime 4 menolak 403`() = runBlocking {
        val c = bd(refuses("nino4"), source("same", listOf("Jujutsu Kaisen 0 BD", "Tenki no Ko [BD]")), source("kuro", listOf("Tenki no Ko BD", "Oshi no Ko BD")), source("nino3"))
        assertEquals("judul kembar tampil sekali", listOf("Jujutsu Kaisen 0 BD", "Tenki no Ko [BD]", "Oshi no Ko BD") to false, c.page(1))
    }

    @Test fun `filter BD kosong tapi bukan galat bila sumber lain sehat`() = runBlocking {
        assertEquals(emptyList<String>() to false, bd(refuses("nino4"), source("same"), refuses("kuro"), refuses("nino3")).page(1))
    }

    @Test fun `filter BD baru galat bila semua sumber gagal`() = runBlocking {
        val c = bd(refuses("nino4"), refuses("same"), { throw java.io.IOException("putus") }, refuses("nino3", 503))
        assertEquals("galat sumber utama", 403, assertThrows(Http::class.java) { runBlocking { c.page(1) } }.status)
    }

    @Test fun `sumber yang menolak dilewati sampai daftar dimulai lagi`() = runBlocking {
        val c = bd(source("a", listOf("Satu")), source("b", listOf("Dua"), listOf("Tiga")), refuses("nino4"))
        assertEquals(listOf("Satu", "Dua") to true, c.page(1)); assertEquals("habis, tanpa halaman gagal di ujungnya", listOf("Tiga") to false, c.page(2))
        assertEquals("cukup ditanya sekali", 1, asked.count { it.startsWith("nino4") })
        c.page(1); assertEquals("dicoba lagi saat daftar dimuat ulang", 2, asked.count { it.startsWith("nino4") })
        assertEquals("semua katalog lain menolak: cukup sumber utama", listOf("Satu") to false, bd(source("a", listOf("Satu")), refuses("b"), refuses("c")).page(1))
    }

    @Test fun `sumber utama yang gagal di tengah gulir digantikan`() = runBlocking {
        val c = bd({ p -> if (p == 1) listOf("Satu") to true else throw Http(403) }, source("b", listOf("Dua"), listOf("Tiga")))
        assertEquals(listOf("Satu") to true, c.page(1)); assertEquals(listOf("Dua") to true, c.page(2)); assertEquals(listOf("Tiga") to false, c.page(3))
        // semuanya putus lalu tersambung lagi: halaman yang sama bisa diulang dari sumber utama
        var off = true
        val d = bd({ p -> if (p > 1 && off) throw java.io.IOException("putus") else listOf("A$p") to (p < 3) }, { if (off) throw java.io.IOException("putus") else listOf("B") to false })
        d.page(1); assertThrows(java.io.IOException::class.java) { runBlocking { d.page(2) } }
        off = false; assertEquals(listOf("A2") to true, d.page(2))
    }

    @Test fun `jaringan satu sumber putus terus tidak menggantung ujung daftar`() = runBlocking {
        val c = bd(source("a", listOf("Satu")), source("b", listOf("Dua"), listOf("Tiga"), listOf("Empat")), { p -> asked += "x$p"; throw java.io.IOException("putus") })
        assertTrue(c.page(1).second); assertTrue(c.page(2).second); assertEquals(listOf("Empat") to false, c.page(3))
        assertEquals("dua kali gagal selagi yang lain menjawab", 2, asked.count { it.startsWith("x") })
    }
}
