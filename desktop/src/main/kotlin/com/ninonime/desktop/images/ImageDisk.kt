package com.ninonime.desktop.images

import com.ninonime.desktop.platform.Dirs
import java.io.File
import java.security.MessageDigest

/** Berkas gambar yang sudah diunduh, supaya sampul tidak diunduh ulang tiap aplikasi dibuka. */
object ImageDisk {
    private const val MAX_BYTES = 300L * 1024 * 1024
    private val dir by lazy { File(Dirs.cache, "img").apply { mkdirs() } }
    private fun file(url: String) = File(dir, MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) })

    fun read(url: String): ByteArray? = runCatching { file(url).takeIf { it.isFile }?.also { it.setLastModified(System.currentTimeMillis()) }?.readBytes() }.getOrNull()

    fun write(url: String, b: ByteArray) {
        runCatching {
            val f = file(url); val tmp = File(f.path + "." + Thread.currentThread().id)
            tmp.writeBytes(b)
            if (!tmp.renameTo(f)) tmp.delete()
        }
    }

    fun size(): Long = dir.listFiles().orEmpty().sumOf { it.length() }
    fun clear() { dir.listFiles().orEmpty().forEach { it.delete() } }
    fun drop(url: String) { runCatching { file(url).delete() } }

    /** Yang paling lama tidak dipakai dibuang bila melewati batas. */
    fun trim() {
        val all = dir.listFiles().orEmpty().sortedBy { it.lastModified() }
        var size = all.sumOf { it.length() }
        for (f in all) { if (size <= MAX_BYTES) break; size -= f.length(); f.delete() }
    }
}
