import com.ninonime.app.data.StaleUpdate
import com.ninonime.app.data.UpdateFile
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UpdateFileTest {
    private val apk = Random(1).nextBytes(300_000)
    private val sha = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }
    private val dir: File = Files.createTempDirectory("up").toFile()
    private val asked = mutableListOf<Long>()

    private fun save(ver: String = "0.2.9-dev", sum: String = sha, size: Long = apk.size.toLong(), code: Int? = null, body: (Int) -> InputStream = { ByteArrayInputStream(apk, it, apk.size - it) }): File =
        UpdateFile.save(dir, ver, sum, size, {}, {}) { from -> asked += from; UpdateFile.Body(code ?: if (from > 0) 206 else 200, body(if (code == 200) 0 else from.toInt())) }

    private fun cut(n: Int) = object : InputStream() {      // sambungan putus setelah n byte
        var i = 0
        override fun read(): Int = throw IOException("tidak dipakai")
        override fun read(b: ByteArray, off: Int, len: Int): Int { if (i >= n) throw IOException("putus"); val c = minOf(len, n - i); apk.copyInto(b, off, i, i + c); i += c; return c }
    }
    private inline fun <reified T> fails(f: () -> Unit) { val e = runCatching(f).exceptionOrNull(); assertTrue(e is T, "dapat $e") }

    @Test fun `unduhan utuh diterima dan tidak diulang`() {
        assertEquals(sha, save().readBytes().let { MessageDigest.getInstance("SHA-256").digest(it).joinToString("") { b -> "%02x".format(b) } })
        save(); assertEquals(listOf(0L), asked)
    }

    @Test fun `terputus lalu dilanjutkan dari byte terakhir`() {
        fails<IOException> { save { cut(100_000) } }
        assertTrue(save().readBytes().contentEquals(apk)); assertEquals(listOf(0L, 100_000L), asked)
    }

    @Test fun `server yang tidak mendukung lanjutan mengirim dari awal`() {
        fails<IOException> { save { cut(100_000) } }
        assertTrue(save(code = 200).readBytes().contentEquals(apk))
    }

    @Test fun `berkas lain ditolak dan tidak tertinggal`() {
        val other = apk.copyOf().also { it[5] = (it[5] + 1).toByte() }
        fails<StaleUpdate> { save { ByteArrayInputStream(other) } }
        fails<StaleUpdate> { save { ByteArrayInputStream(other + other) } }
        assertEquals(0, dir.listFiles()!!.size)
        assertTrue(save().readBytes().contentEquals(apk))
    }

    @Test fun `berkas yang sudah diganti diketahui sebelum diunduh`() {
        val never = object : InputStream() { override fun read(): Int = error("tidak boleh dibaca"); override fun read(b: ByteArray, off: Int, len: Int): Int = error("tidak boleh dibaca") }
        fun get(length: (Long) -> Long, s: (Int) -> InputStream) = UpdateFile.save(dir, "1", sha, apk.size.toLong(), {}, {}) { UpdateFile.Body(if (it > 0) 206 else 200, s(it.toInt()), length(it)) }
        fails<StaleUpdate> { get({ apk.size + 9L }) { never } }
        fails<IOException> { get({ -1 }) { cut(100_000) } }      // sebagian sudah terunduh, lalu berkasnya diganti
        fails<StaleUpdate> { get({ apk.size + 9L - it }) { never } }; assertEquals(0, dir.listFiles()!!.size)
        fails<IOException> { get({ apk.size.toLong() }) { cut(100_000) } }
        assertTrue(get({ apk.size - it }) { ByteArrayInputStream(apk, it, apk.size - it) }.readBytes().contentEquals(apk))
    }

    @Test fun `unduhan pendek atau galat server bukan pembaruan`() {
        fails<IOException> { save { ByteArrayInputStream(apk, 0, 10) } }
        fails<IOException> { save(code = 404) }
        assertTrue(dir.listFiles()!!.none { it.name.endsWith(".apk") })
    }

    @Test fun `versi lama dibersihkan, nama berkas aman`() {
        save(ver = "0.2.8-dev"); val f = save(ver = "../0.2.9")
        assertEquals(dir, f.parentFile); assertEquals(1, dir.listFiles()!!.size)
    }

    @Test fun `keterangan rilis`() {
        assertEquals(sha, UpdateFile.validSha(" ${sha.uppercase()} ")); assertEquals("", UpdateFile.validSha("abc")); assertEquals("", UpdateFile.validSha(""))
        assertEquals("45 MB", UpdateFile.sizeText(44_800_000)); assertEquals("", UpdateFile.sizeText(0)); assertEquals("2,2 MB", UpdateFile.sizeText(2_236_736))
    }
}
