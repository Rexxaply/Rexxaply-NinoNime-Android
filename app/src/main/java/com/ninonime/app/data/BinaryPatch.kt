package com.ninonime.app.data

import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.channels.FileChannel
import java.util.zip.InflaterInputStream

/**
 * Menyusun berkas baru dari berkas lama dan tambalan buatan tools/tambalan/buat.py, supaya pembaruan cukup mengunduh yang berubah.
 * Isi tambalan: "NNT1", lalu aliran zlib berisi ukuran berkas baru dan deretan langkah (letak di berkas lama, banyak yang dijumlahkan, banyak
 * yang disalin) beserta datanya. Murni, diuji di jvm-tests; hasilnya tetap harus dicocokkan SHA-256-nya oleh pemanggil.
 */
object BinaryPatch {
    class Broken(why: String) : IOException("Tambalan rusak: $why")
    private const val CHUNK = 64 * 1024
    private const val MAX = 1L shl 30

    fun apply(old: File, patch: File, out: File, alive: () -> Unit = {}, progress: (Float) -> Unit = {}) {
        patch.inputStream().use { raw ->
            val head = ByteArray(4)
            if (raw.read(head) != 4 || String(head, Charsets.US_ASCII) != "NNT1") throw Broken("bukan tambalan")
            try { DataInputStream(BufferedInputStream(InflaterInputStream(raw), CHUNK)).use { steps(old, it, out, alive, progress) } }
            catch (e: EOFException) { throw Broken("terpotong") } catch (e: java.util.zip.ZipException) { throw Broken("isinya tidak terbaca") }
        }
    }

    private fun steps(old: File, s: DataInputStream, out: File, alive: () -> Unit, progress: (Float) -> Unit) {
        val total = s.readLong(); if (total !in 1..MAX) throw Broken("ukuran $total")
        RandomAccessFile(old, "r").use { f ->
            val size = f.length(); val from = f.channel.map(FileChannel.MapMode.READ_ONLY, 0, size)
            val a = ByteArray(CHUNK); val b = ByteArray(CHUNK); var done = 0L
            out.outputStream().buffered(CHUNK).use { to ->
                while (done < total) {
                    val at = s.readLong(); val add = s.readInt(); val copy = s.readInt()
                    if (add < 0 || copy < 0 || add == 0 && copy == 0 || done + add + copy > total || at < 0 || at + add > size) throw Broken("langkah di luar batas")
                    alive()
                    from.position(at.toInt()); var left = add
                    while (left > 0) {
                        val n = minOf(left, CHUNK); s.readFully(a, 0, n); from.get(b, 0, n)
                        for (i in 0 until n) a[i] = (a[i] + b[i]).toByte()
                        to.write(a, 0, n); left -= n
                    }
                    left = copy
                    while (left > 0) { val n = minOf(left, CHUNK); s.readFully(a, 0, n); to.write(a, 0, n); left -= n }
                    done += add + copy; progress(done.toFloat() / total)
                }
            }
        }
    }
}
