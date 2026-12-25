package com.ninonime.app.data

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/**
 * Mengosongkan metadata MP4 di tempat: lokasi GPS kamera, judul, dan catatan perangkat. Media3 menyalin lokasi video sumber ke hasil ekspor
 * walau videonya dipotong dan dikompres ulang, jadi setiap MP4 yang akan dilihat orang lain wajib lewat sini.
 * Kotak metadata diganti nama menjadi "free" dan isinya dinolkan; ukuran dan letak data lain tetap. Aturannya sama dengan
 * `cloudflare/music-worker/src/mp4.js`. Murni (tanpa API Android), diuji `Mp4MetadataTest`.
 */
object Mp4Metadata {
    private val DROP = setOf("udta", "meta", "uuid")
    private val OPEN = setOf("moov", "trak")
    private val FREE = "free".toByteArray(Charsets.US_ASCII)

    /** false = susunan berkas tidak terbaca, jadi metadatanya tidak bisa dipastikan hilang: jangan dibagikan. */
    fun strip(file: File): Boolean = try {
        RandomAccessFile(file, "rw").use { f -> walk(f, 0, f.length(), top = true) }
    } catch (e: IOException) { false }

    private fun walk(f: RandomAccessFile, start: Long, end: Long, top: Boolean): Boolean {
        var moov = false
        var p = start
        while (p + 8 <= end) {
            f.seek(p)
            var size = f.readInt().toLong() and 0xffffffffL
            val type = String(ByteArray(4).also(f::readFully), Charsets.ISO_8859_1)
            var head = 8
            if (size == 1L) {
                if (p + 16 > end) return top && moov
                size = f.readLong(); head = 16
            } else if (size == 0L) size = end - p
            if (size < head || size > end - p) return top && moov      // sisa rusak di ekor berkas tidak apa-apa bila moov sudah dibersihkan
            if (type in DROP) {
                f.seek(p + 4); f.write(FREE)
                zero(f, p + head, size - head)
            } else if (type in OPEN) {
                if (!walk(f, p + head, p + size, top = false)) return false
                if (type == "moov") moov = true
            }
            p += size
        }
        return !top || moov
    }

    private fun zero(f: RandomAccessFile, at: Long, count: Long) {
        val blank = ByteArray(8192)
        f.seek(at)
        var left = count
        while (left > 0) { val n = minOf(left, blank.size.toLong()).toInt(); f.write(blank, 0, n); left -= n }
    }
}
