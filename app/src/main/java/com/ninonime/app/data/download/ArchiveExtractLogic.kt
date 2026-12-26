package com.ninonime.app.data.download

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream

/**
 * Logika murni (tanpa API Android, diuji di `jvm-tests`) untuk arsip Batch Offline:
 * pengenalan jenis arsip dari ekstensi/magic bytes, pembacaan & ekstraksi ZIP (termasuk ZIP terkunci password
 * tradisional PKWARE/ZipCrypto seperti arsip Alqanime, tanpa pustaka tambahan), serta inventarisasi berkas video.
 */
object ArchiveExtract {
    const val DEFAULT_PASSWORD = "alqanime.net"
    const val KUSONIME_PASSWORD = "kusonime.com"

    /** Password ZIP arsip batch yang dicoba berurutan: Alqanime lalu Kusonime. */
    val DEFAULT_PASSWORDS: List<String> = listOf(DEFAULT_PASSWORD, KUSONIME_PASSWORD)

    enum class Kind { ZIP, RAR, SEVEN_Z, VIDEO, UNKNOWN }

    data class ZipEntryInfo(
        val name: String,
        val method: Int,
        val flags: Int,
        val crc: Long,
        val compressedSize: Long,
        val uncompressedSize: Long,
        val localHeaderOffset: Long,
        val modTime: Int,
    ) {
        val isDirectory: Boolean get() = name.endsWith("/") || name.endsWith("\\")
        val encrypted: Boolean get() = (flags and 1) != 0
    }

    class ZipPasswordException(message: String) : IOException(message)
    class UnsupportedZipException(message: String) : IOException(message)

    private val VIDEO_EXT = setOf("mp4", "mkv", "webm", "m4v", "mov")
    private val ARCHIVE_EXT = setOf("zip", "rar", "7z")

    private fun extOf(name: String): String =
        name.replace('\\', '/').substringAfterLast('/').substringAfterLast('.', "").lowercase(Locale.ROOT)

    fun isVideoFile(name: String): Boolean = extOf(name) in VIDEO_EXT

    fun isArchiveFile(name: String): Boolean = extOf(name) in ARCHIVE_EXT

    /** Tentukan jenis arsip dari magic bytes; ekstensi nama berkas sebagai cadangan. */
    fun kindOf(file: File, nameHint: String = ""): Kind {
        val head = ByteArray(8)
        val n = runCatching {
            file.inputStream().use { ins -> readUpTo(ins, head) }
        }.getOrDefault(0)
        if (n >= 4 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte() &&
            ((head[2].toInt() == 3 && head[3].toInt() == 4) || (head[2].toInt() == 5 && head[3].toInt() == 6) ||
                (head[2].toInt() == 7 && head[3].toInt() == 8))
        ) return Kind.ZIP
        if (n >= 7 && head[0] == 'R'.code.toByte() && head[1] == 'a'.code.toByte() && head[2] == 'r'.code.toByte() &&
            head[3] == '!'.code.toByte() && head[4] == 0x1a.toByte() && head[5] == 0x07.toByte()
        ) return Kind.RAR
        if (n >= 6 && head[0] == 0x37.toByte() && head[1] == 0x7A.toByte() && head[2] == 0xBC.toByte() &&
            head[3] == 0xAF.toByte() && head[4] == 0x27.toByte() && head[5] == 0x1C.toByte()
        ) return Kind.SEVEN_Z
        val ext = extOf(nameHint.ifBlank { file.name })
        return when {
            ext == "zip" -> Kind.ZIP
            ext == "rar" -> Kind.RAR
            ext == "7z" -> Kind.SEVEN_Z
            ext in VIDEO_EXT -> Kind.VIDEO
            else -> Kind.UNKNOWN
        }
    }

    private fun readUpTo(ins: InputStream, buf: ByteArray): Int {
        var total = 0
        while (total < buf.size) {
            val n = ins.read(buf, total, buf.size - total)
            if (n < 0) break
            total += n
        }
        return total
    }

    /** Daftar seluruh berkas video di bawah [dir], terurut berdasarkan jalur relatif. */
    fun videoFilesUnder(dir: File): List<File> =
        dir.walkTopDown().filter { it.isFile && isVideoFile(it.name) }
            .sortedBy { it.relativeTo(dir).path.replace('\\', '/').lowercase(Locale.ROOT) }
            .toList()

    /** Nama entry relatif yang aman (buang akar & cegah path traversal/drive); null bila tidak bisa dipakai. */
    fun safeRelativePath(raw: String): String? {
        val norm = raw.replace('\\', '/').trim().trimStart('/')
        if (norm.isEmpty()) return null
        val parts = norm.split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty() || parts.any { it == ".." || it.contains(':') }) return null
        if (parts.any { it.equals("__MACOSX", true) }) return null
        val last = parts.last()
        if (last.equals(".DS_Store", true) || last.equals("Thumbs.db", true) || last.startsWith("._")) return null
        return parts.joinToString("/")
    }

    /** Baca Central Directory ZIP. Mendukung ZIP standar (EOCD); ZIP64 belum didukung. */
    fun listZipEntries(zip: File): List<ZipEntryInfo> {
        if (!zip.exists() || zip.length() < 22) throw UnsupportedZipException("Arsip ZIP rusak atau kosong.")
        RandomAccessFile(zip, "r").use { raf ->
            val len = raf.length()
            val scanLen = minOf(len, 65_557L).toInt()
            val tail = ByteArray(scanLen)
            raf.seek(len - scanLen)
            raf.readFully(tail)
            var eocd = -1
            for (i in scanLen - 22 downTo 0) {
                if (u32(tail, i) == 0x06054b50L) { eocd = i; break }
            }
            if (eocd < 0) throw UnsupportedZipException("Struktur ZIP tidak ditemukan.")
            var total = u16(tail, eocd + 10).toLong()
            var cdSize = u32(tail, eocd + 12)
            var cdOffset = u32(tail, eocd + 16)
            if (total == 0xFFFFL || cdSize == 0xFFFFFFFFL || cdOffset == 0xFFFFFFFFL) {
                // Cari ZIP64 End of Central Directory Locator (20 byte sebelum EOCD)
                val loc = eocd - 20
                if (loc >= 0 && u32(tail, loc) == 0x07064b50L) {
                    val z64Off = u64(tail, loc + 8)
                    if (z64Off in 0 until len) {
                        raf.seek(z64Off)
                        val z64 = ByteArray(56)
                        raf.readFully(z64)
                        if (u32(z64, 0) == 0x06064b50L) {
                            total = u64(z64, 32)
                            cdSize = u64(z64, 40)
                            cdOffset = u64(z64, 48)
                        }
                    }
                }
            }
            if (cdOffset < 0 || cdOffset + cdSize > len) throw UnsupportedZipException("Central Directory ZIP di luar berkas.")
            raf.seek(cdOffset)
            val cd = ByteArray(cdSize.toInt())
            raf.readFully(cd)
            val out = ArrayList<ZipEntryInfo>()
            var pos = 0
            var count = 0L
            while (count < total && pos + 46 <= cd.size) {
                if (u32(cd, pos) != 0x02014b50L) break
                val flags = u16(cd, pos + 8)
                val method = u16(cd, pos + 10)
                val modTime = u16(cd, pos + 12)
                val crc = u32(cd, pos + 16)
                var comp = u32(cd, pos + 20)
                var uncomp = u32(cd, pos + 24)
                val nameLen = u16(cd, pos + 28)
                val extraLen = u16(cd, pos + 30)
                val commentLen = u16(cd, pos + 32)
                var localOff = u32(cd, pos + 42)
                if (pos + 46 + nameLen + extraLen + commentLen > cd.size) break
                val name = String(cd, pos + 46, nameLen, Charsets.UTF_8)
                // ZIP64 extra field (0x0001) bila nilai 32-bit jenuh
                if (comp == 0xFFFFFFFFL || uncomp == 0xFFFFFFFFL || localOff == 0xFFFFFFFFL) {
                    var ep = pos + 46 + nameLen
                    val eEnd = ep + extraLen
                    while (ep + 4 <= eEnd) {
                        val id = u16(cd, ep)
                        val sz = u16(cd, ep + 2)
                        if (id == 1 && ep + 4 + sz <= eEnd) {
                            var p = ep + 4
                            val eLimit = ep + 4 + sz
                            if (uncomp == 0xFFFFFFFFL && p + 8 <= eLimit) { uncomp = u64(cd, p); p += 8 }
                            if (comp == 0xFFFFFFFFL && p + 8 <= eLimit) { comp = u64(cd, p); p += 8 }
                            if (localOff == 0xFFFFFFFFL && p + 8 <= eLimit) { localOff = u64(cd, p) }
                            break
                        }
                        ep += 4 + sz
                    }
                }
                out += ZipEntryInfo(name, method, flags, crc, comp, uncomp, localOff, modTime)
                pos += 46 + nameLen + extraLen + commentLen
                count++
            }
            return out
        }
    }

    private fun u16(b: ByteArray, i: Int): Int = (b[i].toInt() and 0xff) or ((b[i + 1].toInt() and 0xff) shl 8)
    private fun u32(b: ByteArray, i: Int): Long = byteAt(b, i).toLong() or (byteAt(b, i + 1).toLong() shl 8) or
        (byteAt(b, i + 2).toLong() shl 16) or (byteAt(b, i + 3).toLong() shl 24)
    private fun u64(b: ByteArray, i: Int): Long = u32(b, i) or (u32(b, i + 4) shl 32)
    private fun byteAt(b: ByteArray, i: Int): Int = b[i].toInt() and 0xff

    private fun localDataOffset(raf: RandomAccessFile, entry: ZipEntryInfo): Long {
        raf.seek(entry.localHeaderOffset)
        val lh = ByteArray(30)
        raf.readFully(lh)
        if (u32(lh, 0) != 0x04034b50L) throw UnsupportedZipException("Header lokal ZIP rusak: ${entry.name}")
        val nameLen = u16(lh, 26)
        val extraLen = u16(lh, 28)
        return entry.localHeaderOffset + 30 + nameLen + extraLen
    }

    /**
     * Ekstrak ZIP ke [destDir]. Bila ada entry terenkripsi, password dicoba berurutan: tanpa password (string kosong)
     * lalu [passwords] (bawaan `alqanime.net` lalu `kusonime.com`). Mengembalikan jumlah berkas yang diekstrak.
     */
    fun extractZip(
        zip: File,
        destDir: File,
        passwords: List<String> = DEFAULT_PASSWORDS,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
    ): Int {
        val entries = listZipEntries(zip)
        val files = entries.filter { !it.isDirectory && safeRelativePath(it.name) != null }
        if (files.isEmpty()) return 0
        val anyEncrypted = files.any { it.encrypted }
        val attempts: List<String?> = if (anyEncrypted) (listOf("") + passwords).distinct() else listOf(null)
        var last: IOException? = null
        for (pw in attempts) {
            try {
                if (anyEncrypted) {
                    val firstEnc = files.first { it.encrypted }
                    val ok = verifyZipPassword(zip, firstEnc, pw.orEmpty())
                    if (!ok) throw ZipPasswordException("Password ZIP tidak cocok.")
                }
                destDir.deleteRecursively(); destDir.mkdirs()
                val total = files.sumOf { if (it.uncompressedSize > 0) it.uncompressedSize else it.compressedSize }.coerceAtLeast(1L)
                val done = extractAll(zip, destDir, files, pw, total, onProgress)
                return done
            } catch (e: IOException) {
                last = e
            }
        }
        throw last ?: IOException("Gagal mengekstrak ZIP.")
    }

    private fun extractAll(
        zip: File,
        destDir: File,
        files: List<ZipEntryInfo>,
        password: String?,
        totalBytes: Long,
        onProgress: (Long, Long) -> Unit,
    ): Int {
        var count = 0
        var writtenTotal = 0L
        RandomAccessFile(zip, "r").use { raf ->
            for (e in files) {
                val rel = safeRelativePath(e.name) ?: continue
                if (e.method != 0 && e.method != 8) throw UnsupportedZipException("Metode kompresi ZIP ${e.method} belum didukung.")
                val outFile = File(destDir, rel)
                val canonDir = destDir.canonicalFile
                if (!outFile.canonicalFile.path.startsWith(canonDir.path + File.separator)) continue
                outFile.parentFile?.mkdirs()
                val dataStart = localDataOffset(raf, e)
                raf.seek(dataStart)
                var payloadLen = e.compressedSize
                val crypto: ZipCrypto?
                if (e.encrypted) {
                    val header = ByteArray(12)
                    raf.readFully(header)
                    crypto = ZipCrypto(password.orEmpty())
                    for (i in header.indices) {
                        val c = header[i].toInt() and 0xff
                        val plain = c xor crypto.decryptByte()
                        crypto.updateKeys(plain)
                        header[i] = plain.toByte()
                    }
                    val check = header[11].toInt() and 0xff
                    val expected = if ((e.flags and 8) != 0) ((e.modTime ushr 8) and 0xff) else ((e.crc ushr 24) and 0xff).toInt()
                    if (check != expected) throw ZipPasswordException("Password ZIP tidak cocok.")
                    payloadLen -= 12
                } else crypto = null
                if (payloadLen < 0) throw UnsupportedZipException("Ukuran entry ZIP tidak valid.")
                // stream data mentah (terdekripsi bila perlu) sepanjang payloadLen dari posisi raf saat ini
                val raw = SliceInputStream(raf, payloadLen, crypto)
                val out = FileOutputStream(outFile)
                val crc = CRC32()
                try {
                    val src: InputStream = if (e.method == 8) InflaterInputStream(raw, Inflater(true), 64 * 1024) else raw
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = src.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        crc.update(buf, 0, n)
                        writtenTotal += n
                        onProgress(writtenTotal.coerceAtMost(totalBytes), totalBytes)
                    }
                } finally {
                    out.close()
                }
                if (e.uncompressedSize > 0 && crc.value != e.crc) {
                    throw ZipPasswordException("CRC ${e.name} tidak cocok (password salah atau arsip rusak).")
                }
                count++
            }
        }
        return count
    }

    private class SliceInputStream(
        private val raf: RandomAccessFile,
        length: Long,
        private val crypto: ZipCrypto?,
    ) : InputStream() {
        private var left = length
        override fun read(): Int {
            if (left <= 0) return -1
            val b = raf.read()
            if (b < 0) return -1
            left--
            return if (crypto == null) b else {
                val plain = b xor crypto.decryptByte()
                crypto.updateKeys(plain)
                plain
            }
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (left <= 0) return -1
            val want = minOf(len.toLong(), left).toInt()
            val n = raf.read(b, off, want)
            if (n <= 0) return -1
            if (crypto != null) {
                for (i in off until off + n) {
                    val c = b[i].toInt() and 0xff
                    val plain = c xor crypto.decryptByte()
                    crypto.updateKeys(plain)
                    b[i] = plain.toByte()
                }
            }
            left -= n
            return n
        }

        override fun close() { /* RandomAccessFile milik pemanggil */ }
    }

    /** Algoritma ZipCrypto (enkripsi tradisional PKZIP) — cukup untuk dekripsi. */
    class ZipCrypto(password: String) {
        private var k0 = 0x12345678L
        private var k1 = 0x23456789L
        private var k2 = 0x34567890L

        init {
            for (b in password.toByteArray(Charsets.UTF_8)) updateKeys(b.toInt() and 0xff)
        }

        fun decryptByte(): Int {
            val temp = (k2 or 2L) and 0xffffL
            return (((temp * (temp xor 1L)) ushr 8) and 0xffL).toInt()
        }

        fun updateKeys(byte: Int) {
            val c = byte and 0xff
            k0 = crc32(k0, c)
            k1 = ((k1 + (k0 and 0xff)) * 134775813L + 1L) and 0xffffffffL
            k2 = crc32(k2, ((k1 ushr 24) and 0xff).toInt())
        }

        private fun crc32(crc: Long, b: Int): Long =
            ((crc ushr 8) xor CRC_TABLE[(crc.toInt() xor b) and 0xff].toLong()) and 0xffffffffL

        companion object {
            private val CRC_TABLE = IntArray(256) { n ->
                var c = n
                repeat(8) { c = if ((c and 1) != 0) (c ushr 1) xor 0xEDB88320L.toInt() else c ushr 1 }
                c
            }
        }
    }

    /** Periksa apakah [password] cocok dengan 12-byte header enkripsi entry ZIP. */
    fun verifyZipPassword(zip: File, entry: ZipEntryInfo, password: String): Boolean {
        if (!entry.encrypted) return true
        return runCatching {
            RandomAccessFile(zip, "r").use { raf ->
                val dataStart = localDataOffset(raf, entry)
                raf.seek(dataStart)
                val header = ByteArray(12)
                raf.readFully(header)
                val crypto = ZipCrypto(password)
                for (i in header.indices) {
                    val c = header[i].toInt() and 0xff
                    val plain = c xor crypto.decryptByte()
                    crypto.updateKeys(plain)
                    header[i] = plain.toByte()
                }
                val check = header[11].toInt() and 0xff
                val expected = if ((entry.flags and 8) != 0) ((entry.modTime ushr 8) and 0xff) else ((entry.crc ushr 24) and 0xff).toInt()
                check == expected
            }
        }.getOrDefault(false)
    }
}
