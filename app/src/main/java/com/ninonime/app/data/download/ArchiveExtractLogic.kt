package com.ninonime.app.data.download

import com.github.junrar.Archive
import com.github.junrar.exception.CrcErrorException
import com.github.junrar.exception.RarException
import com.github.junrar.exception.WrongPasswordException
import org.apache.commons.compress.archivers.sevenz.SevenZFile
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
 * tradisional PKWARE/ZipCrypto seperti arsip Alqanime, tanpa pustaka tambahan), RAR4/RAR5 (junrar), dan 7Z
 * (commons-compress + xz), serta inventarisasi berkas video & subtitle.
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
    class ArchivePasswordException(message: String, cause: Throwable? = null) : IOException(message, cause)

    private val VIDEO_EXT = setOf("mp4", "mkv", "webm", "m4v", "mov")
    private val ARCHIVE_EXT = setOf("zip", "rar", "7z")
    private val SUBTITLE_EXT = setOf("ass", "ssa", "srt", "vtt")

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

    // ------------------------------------------------------------------------------------------------ subtitle

    fun isSubtitleFile(name: String): Boolean = extOf(name) in SUBTITLE_EXT

    /** MIME subtitle yang tepat untuk ExoPlayer: `.ass`/`.ssa` = SSA, `.srt` = SubRip, `.vtt` = WebVTT. */
    fun subtitleMime(name: String): String = when (extOf(name)) {
        "ass", "ssa" -> "text/x-ssa"
        "srt" -> "application/x-subrip"
        else -> "text/vtt"
    }

    /** Semua berkas subtitle (`.ass`/`.ssa`/`.srt`/`.vtt`) di bawah [dir], terurut berdasarkan jalur relatif. */
    fun subtitleFilesUnder(dir: File): List<File> =
        dir.walkTopDown().filter { it.isFile && isSubtitleFile(it.name) }
            .sortedBy { it.relativeTo(dir).path.replace('\\', '/').lowercase(Locale.ROOT) }
            .toList()

    /** Label baris Batch yang berarti paket subtitle (mis. "Subtitle (Softsub)"). */
    fun looksLikeSubtitleQuality(label: String): Boolean {
        val t = label.trim().lowercase(Locale.ROOT)
        return t.contains("subtitle") || t.contains("softsub")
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

    // ------------------------------------------------------------------------------------------------ RAR & 7Z

    /** Ukuran hasil ekstrak (tak terkompresi) untuk cek ruang; 0 bila tidak bisa dibaca. */
    fun uncompressedSize(
        file: File,
        kind: Kind,
        nameHint: String = "",
        passwords: List<String> = DEFAULT_PASSWORDS,
    ): Long = runCatching {
        when (kind) {
            Kind.ZIP -> listZipEntries(file).filter { !it.isDirectory }
                .sumOf { it.uncompressedSize.coerceAtLeast(it.compressedSize) }
            Kind.RAR -> {
                val attempts: List<String?> = listOf(null) + passwords
                var size = -1L
                for (pw in attempts) {
                    val r = runCatching {
                        openRar(file, pw).use { ar ->
                            ar.fileHeaders.filter { !it.isDirectory }.sumOf { it.fullUnpackSize.coerceAtLeast(0L) }
                        }
                    }
                    if (r.isSuccess) { size = r.getOrDefault(0L); break }
                }
                if (size < 0) 0L else size
            }
            Kind.SEVEN_Z -> {
                val attempts: List<String?> = listOf(null) + passwords
                var size = -1L
                for (pw in attempts) {
                    val r = runCatching { sevenZTotalSize(file, pw) }
                    if (r.isSuccess) { size = r.getOrDefault(0L); break }
                }
                if (size < 0) 0L else size
            }
            else -> 0L
        }
    }.getOrDefault(0L)

    /** Ekstrak arsip sesuai jenisnya (ZIP/RAR/7Z) dengan password bawaan berurutan. */
    fun extractArchive(
        file: File,
        kind: Kind,
        destDir: File,
        nameHint: String = "",
        passwords: List<String> = DEFAULT_PASSWORDS,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
    ): Int = when (kind) {
        Kind.ZIP -> extractZip(file, destDir, passwords, onProgress)
        Kind.RAR -> extractRar(file, destDir, passwords, onProgress)
        Kind.SEVEN_Z -> extractSevenZ(file, destDir, passwords, onProgress)
        else -> throw UnsupportedZipException("Jenis arsip tidak didukung.")
    }

    private fun openRar(file: File, password: String?): Archive =
        if (password == null) Archive(file) else Archive(file, password)

    /**
     * Ekstrak RAR4/RAR5 ke [destDir]. Password dicoba berurutan: tanpa password lalu [passwords]
     * (`alqanime.net`, `kusonime.com`); mendukung password berkas maupun header terenkripsi.
     */
    fun extractRar(
        rar: File,
        destDir: File,
        passwords: List<String> = DEFAULT_PASSWORDS,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
    ): Int {
        try {
            return runStaged(destDir, passwords) { staging, pw -> extractRarOnce(rar, staging, pw, onProgress) }
        } catch (e: Exception) {
            val msg = when (e) {
                is WrongPasswordException, is CrcErrorException -> "Password arsip RAR tidak cocok."
                else -> e.message?.takeIf { it.isNotBlank() } ?: "Gagal mengekstrak RAR."
            }
            throw ArchivePasswordException(msg, e.takeIf { it !is WrongPasswordException && it !is CrcErrorException })
        }
    }

    /**
     * Coba ekstrak ke folder sementara dengan tiap password (tanpa password lalu [passwords]) dan gabungkan ke [destDir]
     * hanya bila berhasil, supaya percobaan password salah tidak mengotori/menghapus isi [destDir] yang sudah ada.
     */
    private fun runStaged(destDir: File, passwords: List<String>, extract: (File, String?) -> Int): Int {
        val attempts: List<String?> = (listOf(null) + passwords).distinct()
        val parent = destDir.absoluteFile.parentFile ?: destDir.absoluteFile
        parent.mkdirs()
        val staging = File(parent, ".${destDir.name}.staging-${System.nanoTime()}")
        var last: Exception? = null
        for (pw in attempts) {
            try {
                staging.deleteRecursively(); staging.mkdirs()
                val count = extract(staging, pw)
                destDir.mkdirs()
                mergeInto(staging, destDir)
                return count
            } catch (e: Exception) {
                last = e
            } finally {
                runCatching { staging.deleteRecursively() }
            }
        }
        throw last ?: IOException("Gagal mengekstrak arsip.")
    }

    private fun mergeInto(from: File, to: File) {
        val files = from.walkTopDown().filter { it.isFile }.toList()
        for (f in files) {
            val rel = safeRelativePath(f.relativeTo(from).path) ?: continue
            val out = File(to, rel)
            out.parentFile?.mkdirs()
            if (out.exists()) out.delete()
            if (!f.renameTo(out)) f.copyTo(out, overwrite = true)
        }
    }

    private fun extractRarOnce(
        rar: File,
        destDir: File,
        password: String?,
        onProgress: (Long, Long) -> Unit,
    ): Int {
        openRar(rar, password).use { ar ->
            val headers = ar.fileHeaders.filter { h -> !h.isDirectory && safeRelativePath(h.fileName ?: "") != null }
            if (headers.isEmpty()) return 0
            val total = headers.sumOf { it.fullUnpackSize.coerceAtLeast(0L) }.coerceAtLeast(1L)
            val canonDir = destDir.canonicalFile
            var written = 0L
            var count = 0
            for (h in headers) {
                val rel = safeRelativePath(h.fileName ?: "") ?: continue
                val out = File(destDir, rel)
                if (!out.canonicalFile.path.startsWith(canonDir.path + File.separator)) continue
                out.parentFile?.mkdirs()
                FileOutputStream(out).use { os -> ar.extractFile(h, os) }
                written += h.fullUnpackSize.coerceAtLeast(out.length())
                onProgress(written.coerceAtMost(total), total)
                count++
            }
            return count
        }
    }

    private fun openSevenZ(file: File, password: String?): SevenZFile =
        SevenZFile.builder().setFile(file).also { if (password != null) it.setPassword(password.toCharArray()) }.get()

    private fun sevenZTotalSize(file: File, password: String?): Long {
        openSevenZ(file, password).use { z ->
            var total = 0L
            while (true) {
                val e = z.nextEntry ?: break
                if (!e.isDirectory && e.hasStream()) total += e.size.coerceAtLeast(0L)
            }
            return total
        }
    }

    /**
     * Ekstrak 7Z (termasuk 7Z terenkripsi AES) ke [destDir]. Password dicoba berurutan: tanpa password lalu
     * [passwords]. Gagal password salah → [ArchivePasswordException] bila semua percobaan gagal.
     */
    fun extractSevenZ(
        file: File,
        destDir: File,
        passwords: List<String> = DEFAULT_PASSWORDS,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
    ): Int {
        val attempts = (listOf(null) + passwords).distinct()
        try {
            return runStaged(destDir, passwords) { staging, pw -> extractSevenZOnce(file, staging, pw, onProgress) }
        } catch (e: Exception) {
            val msg = e.message?.takeIf { it.isNotBlank() } ?: "Gagal mengekstrak 7Z."
            throw ArchivePasswordException(if (attempts.size > 1) "Password arsip 7Z tidak cocok ($msg)." else msg, e)
        }
    }

    private fun extractSevenZOnce(
        file: File,
        destDir: File,
        password: String?,
        onProgress: (Long, Long) -> Unit,
    ): Int {
        val total = sevenZTotalSize(file, password).coerceAtLeast(1L)
        val canonDir = destDir.canonicalFile
        var done = 0L
        var count = 0
        openSevenZ(file, password).use { z ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val e = z.nextEntry ?: break
                if (e.isDirectory || !e.hasStream()) continue
                val rel = safeRelativePath(e.name ?: "") ?: continue
                val out = File(destDir, rel)
                if (!out.canonicalFile.path.startsWith(canonDir.path + File.separator)) continue
                out.parentFile?.mkdirs()
                FileOutputStream(out).use { os ->
                    while (true) {
                        val n = z.read(buf)
                        if (n < 0) break
                        if (n == 0) continue
                        os.write(buf, 0, n)
                        done += n
                        onProgress(done.coerceAtMost(total), total)
                    }
                }
                count++
            }
        }
        return count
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
