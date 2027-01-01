package com.ninonime.app.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

/** Isi berkas tidak sama dengan yang diumumkan (biasanya rilis lebih baru sudah menggantikannya di alamat yang sama). */
class StaleUpdate : IOException("Berkas pembaruan tidak cocok")

/** Mengunduh APK pembaruan ke HP: bisa dilanjutkan bila terputus, dan hanya diterima bila SHA-256-nya cocok (murni, diuji jvm-tests). */
object UpdateFile {
    /** [length] = panjang kiriman menurut server; -1 = tidak disebut. */
    class Body(val code: Int, val stream: InputStream, val length: Long = -1)

    private val SHA = Regex("[0-9a-f]{64}")
    fun validSha(s: String): String = s.trim().lowercase().takeIf { SHA.matches(it) }.orEmpty()
    fun sizeText(bytes: Long): String = if (bytes <= 0) "" else if (bytes < 9_500_000) "%.1f MB".format(java.util.Locale.forLanguageTag("id-ID"), bytes / 1_000_000f) else "${(bytes + 500_000) / 1_000_000} MB"

    /** [open] membuka unduhan mulai byte tertentu; [alive] melempar bila dibatalkan. Berkas versi lain di [dir] dibuang. */
    fun save(dir: File, version: String, sha: String, size: Long, alive: () -> Unit, progress: (Long) -> Unit, open: (Long) -> Body): File {
        val name = version.filter { it.isLetterOrDigit() || it == '.' || it == '-' }
        val done = File(dir, "$name.apk"); val part = File(dir, "$name.part")
        dir.mkdirs()
        dir.listFiles()?.forEach { if (it != done && it != part) it.delete() }
        if (done.isFile) { if (hash(done, alive) == sha) { progress(done.length()); return done }; done.delete() }
        if (size > 0 && part.length() > size) part.delete()
        val from = part.length()
        if (from == 0L || size <= 0 || from < size) {
            val b = open(from)
            b.stream.use { s ->
                if (b.code == 416) part.delete()
                if (b.code != 200 && b.code != 206) throw IOException("HTTP ${b.code}")
                val resume = from > 0 && b.code == 206
                var n = if (resume) from else 0L
                // panjangnya lain: berkasnya sudah diganti rilis baru, jadi tidak perlu diunduh sampai habis dulu untuk mengetahuinya
                if (size > 0 && b.length >= 0 && n + b.length != size) { part.delete(); throw StaleUpdate() }
                progress(n)
                FileOutputStream(part, resume).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        alive()
                        val r = s.read(buf); if (r < 0) break
                        out.write(buf, 0, r); n += r
                        if (size in 1 until n) break      // lebih besar dari yang diumumkan: pasti bukan berkas ini
                        progress(n)
                    }
                }
            }
            if (size > 0 && part.length() < size) throw IOException("Unduhan terputus")
        }
        if (hash(part, alive) != sha) { part.delete(); throw StaleUpdate() }
        if (!part.renameTo(done)) throw IOException("Berkas tidak bisa disimpan")
        return done
    }

    /** APK versi itu bila sudah siap dari sebelumnya. */
    fun have(dir: File, version: String, sha: String, alive: () -> Unit): File? =
        File(dir, version.filter { it.isLetterOrDigit() || it == '.' || it == '-' } + ".apk").takeIf { it.isFile && hash(it, alive) == sha }

    /** Menyusun APK versi itu sendiri lewat [make] (tambalan); berkasnya diterima hanya bila SHA-256-nya cocok, sama seperti hasil unduhan. Berkas versi lain dibuang. */
    fun build(dir: File, version: String, sha: String, alive: () -> Unit, make: (File) -> Unit): File {
        dir.mkdirs()
        val name = version.filter { it.isLetterOrDigit() || it == '.' || it == '-' }
        val done = File(dir, "$name.apk"); val part = File(dir, "$name.susun")
        dir.listFiles()?.forEach { if (it.isFile) it.delete() }
        try {
            make(part)
            if (hash(part, alive) != sha) throw BinaryPatch.Broken("hasilnya tidak sama")
            if (!part.renameTo(done)) throw IOException("Berkas tidak bisa disimpan")
            return done
        } finally { part.delete() }
    }

    fun hash(f: File, alive: () -> Unit): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s -> val buf = ByteArray(64 * 1024); while (true) { alive(); val r = s.read(buf); if (r < 0) break; md.update(buf, 0, r) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
