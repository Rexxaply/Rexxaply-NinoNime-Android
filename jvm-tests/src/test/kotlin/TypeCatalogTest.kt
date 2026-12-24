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
}
