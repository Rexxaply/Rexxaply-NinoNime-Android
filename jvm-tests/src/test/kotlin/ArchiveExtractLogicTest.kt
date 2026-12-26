import com.ninonime.app.data.download.ArchiveExtract
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ArchiveExtractLogicTest {
    private fun tempDir(name: String): File =
        File(System.getProperty("java.io.tmpdir"), "nn-archive-test-$name-${System.nanoTime()}").apply { mkdirs(); deleteOnExit() }

    @Test fun `kindOf mengenali magic bytes dan ekstensi cadangan`() {
        val dir = tempDir("kind")
        fun file(name: String, head: IntArray): File = File(dir, name).also { f ->
            f.writeBytes(ByteArray(head.size) { head[it].toByte() })
        }
        assertEquals(ArchiveExtract.Kind.ZIP, ArchiveExtract.kindOf(file("a.bin", intArrayOf(0x50, 0x4b, 3, 4))))
        assertEquals(ArchiveExtract.Kind.ZIP, ArchiveExtract.kindOf(file("b.bin", intArrayOf(0x50, 0x4b, 5, 6))))
        assertEquals(ArchiveExtract.Kind.RAR, ArchiveExtract.kindOf(file("c.bin", intArrayOf(0x52, 0x61, 0x72, 0x21, 0x1a, 7, 0))))
        assertEquals(ArchiveExtract.Kind.SEVEN_Z, ArchiveExtract.kindOf(file("d.bin", intArrayOf(0x37, 0x7a, 0xbc, 0xaf, 0x27, 0x1c))))
        assertEquals(ArchiveExtract.Kind.VIDEO, ArchiveExtract.kindOf(file("ep01.mp4", intArrayOf(0, 0, 0, 0))))
        assertEquals(ArchiveExtract.Kind.VIDEO, ArchiveExtract.kindOf(file("ep02.MKV", intArrayOf(0, 0, 0, 0))))
        // ekstensi arsip dipakai bila magic tak dikenal / kosong
        assertEquals(ArchiveExtract.Kind.RAR, ArchiveExtract.kindOf(file("archive.rar", intArrayOf(1, 2, 3))))
        assertEquals(ArchiveExtract.Kind.ZIP, ArchiveExtract.kindOf(File(dir, "kosong.zip")))
        assertEquals(ArchiveExtract.Kind.UNKNOWN, ArchiveExtract.kindOf(file("data.txt", intArrayOf(1, 2, 3, 4))))
        assertTrue(ArchiveExtract.isVideoFile("folder/Ep01.mp4"))
        assertTrue(ArchiveExtract.isArchiveFile("a/b.7z"))
        assertFalse(ArchiveExtract.isArchiveFile("a/b.mp4"))
    }

    @Test fun `safeRelativePath membuang akar dan menolak traversal`() {
        assertEquals("folder/Ep01.mp4", ArchiveExtract.safeRelativePath("folder/Ep01.mp4"))
        assertEquals("folder/Ep01.mp4", ArchiveExtract.safeRelativePath("\\folder\\Ep01.mp4"))
        assertEquals("folder/Ep01.mp4", ArchiveExtract.safeRelativePath("/folder/./Ep01.mp4"))
        assertNull(ArchiveExtract.safeRelativePath(""))
        assertNull(ArchiveExtract.safeRelativePath("/"))
        assertNull(ArchiveExtract.safeRelativePath("../Ep01.mp4"))
        assertNull(ArchiveExtract.safeRelativePath("folder/../../Ep01.mp4"))
        assertNull(ArchiveExtract.safeRelativePath("C:/videos/Ep01.mp4"))
        assertNull(ArchiveExtract.safeRelativePath("__MACOSX/folder/Ep01.mp4"))
        assertNull(ArchiveExtract.safeRelativePath("folder/.DS_Store"))
        assertNull(ArchiveExtract.safeRelativePath("folder/Thumbs.db"))
        assertNull(ArchiveExtract.safeRelativePath("folder/._Ep01.mp4"))
    }

    @Test fun `daftar dan ekstrak ZIP biasa ke folder tujuan`() {
        val dir = tempDir("zip")
        val zip = File(dir, "batch.zip")
        val payload1 = "video-satu".toByteArray()
        val payload2 = "video-dua-lebih-panjang".repeat(50).toByteArray()
        ZipOutputStream(zip.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("Batch 720p/"))
            z.closeEntry()
            z.putNextEntry(ZipEntry("Batch 720p/Ep01.mp4"))
            z.write(payload1)
            z.closeEntry()
            z.putNextEntry(ZipEntry("Batch 720p/Ep02.mkv"))
            z.write(payload2)
            z.closeEntry()
            z.putNextEntry(ZipEntry("Catatan.txt"))
            z.write("bukan video".toByteArray())
            z.closeEntry()
        }
        val entries = ArchiveExtract.listZipEntries(zip)
        assertEquals(4, entries.size)
        assertTrue(entries[0].isDirectory)
        assertFalse(entries[1].isDirectory)
        assertEquals("Batch 720p/Ep01.mp4", entries[1].name)
        assertEquals(payload1.size.toLong(), entries[1].uncompressedSize)
        assertFalse(entries[1].encrypted)

        val out = File(dir, "out")
        var lastDone = 0L
        var lastTotal = 0L
        val count = ArchiveExtract.extractZip(zip, out) { done, total -> lastDone = done; lastTotal = total }
        assertEquals(3, count)
        assertTrue(out.resolve("Batch 720p/Ep01.mp4").exists())
        assertContentEquals(payload1, out.resolve("Batch 720p/Ep01.mp4").readBytes())
        assertContentEquals(payload2, out.resolve("Batch 720p/Ep02.mkv").readBytes())
        val totalPayload = payload1.size + payload2.size.toLong() + "bukan video".toByteArray().size
        assertEquals(totalPayload, lastDone)
        assertEquals(lastDone, lastTotal)
        val videos = ArchiveExtract.videoFilesUnder(out)
        assertEquals(listOf("Batch 720p/Ep01.mp4", "Batch 720p/Ep02.mkv"), videos.map { it.relativeTo(out).path.replace('\\', '/') })
    }

    @Test fun `ZIP terkunci ZipCrypto terbuka dengan password alqanime_net`() {
        val dir = tempDir("zipcrypto")
        val zip = File(dir, "locked.zip")
        val plain = "isi-video-rahasia".repeat(30).toByteArray()
        writeEncryptedStoredZip(zip, "Batch/Ep01.mp4", plain, ArchiveExtract.DEFAULT_PASSWORD)
        val entries = ArchiveExtract.listZipEntries(zip)
        assertEquals(1, entries.size)
        assertTrue(entries[0].encrypted)
        assertEquals(plain.size.toLong(), entries[0].uncompressedSize)
        assertEquals(plain.size + 12L, entries[0].compressedSize)

        // extractZip mencoba tanpa password lalu alqanime.net
        val out = File(dir, "out")
        val count = ArchiveExtract.extractZip(zip, out)
        assertEquals(1, count)
        assertContentEquals(plain, out.resolve("Batch/Ep01.mp4").readBytes())

        // password salah ditolak
        assertFailsWith<ArchiveExtract.ZipPasswordException> {
            ArchiveExtract.extractZip(zip, File(dir, "bad"), passwords = listOf("salah"))
        }
    }

    @Test fun `ZIP terkunci ZipCrypto Kusonime terbuka dengan password kusonime_com`() {
        val dir = tempDir("zipcrypto-kusonime")
        val zip = File(dir, "locked.zip")
        val plain = "isi-batch-kusonime".repeat(20).toByteArray()
        writeEncryptedStoredZip(zip, "Batch/Ep01.mp4", plain, ArchiveExtract.KUSONIME_PASSWORD)
        assertEquals("alqanime.net", ArchiveExtract.DEFAULT_PASSWORD)
        assertEquals(listOf("alqanime.net", "kusonime.com"), ArchiveExtract.DEFAULT_PASSWORDS)

        val out = File(dir, "out")
        assertEquals(1, ArchiveExtract.extractZip(zip, out))
        assertContentEquals(plain, out.resolve("Batch/Ep01.mp4").readBytes())
    }

    @Test fun `videoFilesUnder hanya berkas video terurut`() {
        val dir = tempDir("videos")
        File(dir, "b.mp4").apply { parentFile.mkdirs(); writeText("b") }
        File(dir, "sub/c.MKV").apply { parentFile.mkdirs(); writeText("c") }
        File(dir, "sub/a.mkv").apply { parentFile.mkdirs(); writeText("a") }
        File(dir, "cover.jpg").writeText("x")
        File(dir, "notes.txt").writeText("x")
        val rel = ArchiveExtract.videoFilesUnder(dir).map { it.relativeTo(dir).path.replace('\\', '/') }
        assertEquals(listOf("b.mp4", "sub/a.mkv", "sub/c.MKV"), rel)
    }

    /** Tulis ZIP 1 entry metode STORED yang dienkripsi ZipCrypto (cukup untuk menguji pembaca). */
    private fun writeEncryptedStoredZip(target: File, name: String, plain: ByteArray, password: String) {
        val nameBytes = name.toByteArray(Charsets.UTF_8)
        val crc = CRC32().apply { update(plain) }.value
        val modTime = 0x4a5b // 10:32:54
        val modDate = 0x5721 // 2026-01-01
        val flags = 1 // terenkripsi, CRC diketahui (bukan data descriptor)
        val method = 0 // stored
        val data = ByteArray(12 + plain.size)
        val crypto = ArchiveExtract.ZipCrypto(password)
        val header = ByteArray(12)
        for (i in 0 until 11) header[i] = (i * 7 + 3).toByte()
        header[11] = ((crc ushr 24) and 0xff).toByte()
        for (i in 0 until 12) {
            val p = header[i].toInt() and 0xff
            val c = p xor crypto.decryptByte()
            crypto.updateKeys(p)
            data[i] = c.toByte()
        }
        for (i in plain.indices) {
            val p = plain[i].toInt() and 0xff
            val c = p xor crypto.decryptByte()
            crypto.updateKeys(p)
            data[12 + i] = c.toByte()
        }
        val localOff = 0L
        val local = ByteArray(30 + nameBytes.size + data.size)
        putU32(local, 0, 0x04034b50L)
        putU16(local, 4, 20)
        putU16(local, 6, flags)
        putU16(local, 8, method)
        putU16(local, 10, modTime)
        putU16(local, 12, modDate)
        putU32(local, 14, crc)
        putU32(local, 18, data.size.toLong())
        putU32(local, 22, plain.size.toLong())
        putU16(local, 26, nameBytes.size)
        putU16(local, 28, 0)
        System.arraycopy(nameBytes, 0, local, 30, nameBytes.size)
        System.arraycopy(data, 0, local, 30 + nameBytes.size, data.size)

        val cdOffset = local.size.toLong()
        val cd = ByteArray(46 + nameBytes.size)
        putU32(cd, 0, 0x02014b50L)
        putU16(cd, 4, 20)
        putU16(cd, 6, 20)
        putU16(cd, 8, flags)
        putU16(cd, 10, method)
        putU16(cd, 12, modTime)
        putU16(cd, 14, modDate)
        putU32(cd, 16, crc)
        putU32(cd, 20, data.size.toLong())
        putU32(cd, 24, plain.size.toLong())
        putU16(cd, 28, nameBytes.size)
        putU16(cd, 30, 0)
        putU16(cd, 32, 0)
        putU16(cd, 34, 0)
        putU16(cd, 36, 0)
        putU32(cd, 38, 0)
        putU32(cd, 42, localOff)
        System.arraycopy(nameBytes, 0, cd, 46, nameBytes.size)

        val eocd = ByteArray(22)
        putU32(eocd, 0, 0x06054b50L)
        putU16(eocd, 4, 0)
        putU16(eocd, 6, 0)
        putU16(eocd, 8, 1)
        putU16(eocd, 10, 1)
        putU32(eocd, 12, cd.size.toLong())
        putU32(eocd, 16, cdOffset)
        putU16(eocd, 20, 0)

        val out = ByteArrayOutputStream()
        out.write(local); out.write(cd); out.write(eocd)
        target.writeBytes(out.toByteArray())
    }

    private fun putU16(b: ByteArray, off: Int, v: Int) {
        b[off] = (v and 0xff).toByte()
        b[off + 1] = ((v ushr 8) and 0xff).toByte()
    }

    private fun putU32(b: ByteArray, off: Int, v: Long) {
        for (i in 0..3) b[off + i] = ((v ushr (8 * i)) and 0xff).toByte()
    }
}
