package com.ninonime.desktop.player.mpv

import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.SocketChannel

/** Satu sambungan baris-per-baris ke mpv: pipa bernama di Windows, soket di Linux (untuk uji). */
internal interface Wire : Closeable {
    fun write(line: String)
    /** Baris berikutnya; null = mpv sudah menutup sambungannya. */
    fun read(): String?
}

internal object Wires {
    val windows = System.getProperty("os.name").startsWith("Windows")
    fun path(id: String) = if (windows) "\\\\.\\pipe\\ninonime-$id" else File(System.getProperty("java.io.tmpdir"), "ninonime-$id.sock").path

    /** Mencoba terus sampai mpv siap menerima, selama [alive]. */
    fun open(path: String, alive: () -> Boolean, limitMs: Long = 15_000): Wire {
        val end = System.nanoTime() + limitMs * 1_000_000
        while (true) {
            try { return if (windows) PipeWire(path) else SocketWire(path) } catch (e: IOException) {
                if (!alive()) throw IOException("mpv tertutup saat dibuka", e)
                if (System.nanoTime() > end) throw e
                Thread.sleep(40)
            }
        }
    }
}

/** Pipa sinkron Windows: membaca dan menulis bersamaan saling menunggu, jadi [MpvLink] memakai dua sambungan. */
private class PipeWire(path: String) : Wire {
    private val file = RandomAccessFile(path, "rw")
    private val out = FileOutputStream(file.fd)
    private val lines = FileInputStream(file.fd).lineReader()
    override fun write(line: String) = out.write((line + "\n").toByteArray())
    override fun read() = lines()
    override fun close() = file.close()
}

private class SocketWire(path: String) : Wire {
    private val ch = SocketChannel.open(UnixDomainSocketAddress.of(path))
    private val lines = object : InputStream() {
        override fun read() = throw UnsupportedOperationException()
        override fun read(b: ByteArray, off: Int, len: Int) = ch.read(ByteBuffer.wrap(b, off, len))
    }.lineReader()
    override fun write(line: String) { val b = ByteBuffer.wrap((line + "\n").toByteArray()); while (b.hasRemaining()) ch.write(b) }
    override fun read() = lines()
    override fun close() = ch.close()
}

private fun InputStream.lineReader(): () -> String? {
    val r = bufferedReader()
    return { try { r.readLine() } catch (e: IOException) { null } }
}
