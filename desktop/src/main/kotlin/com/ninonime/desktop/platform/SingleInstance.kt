package com.ninonime.desktop.platform

import java.io.File
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileLock
import javax.swing.SwingUtilities
import kotlin.concurrent.thread

/**
 * Hanya satu NinoNime yang boleh berjalan. Dua sekaligus akan memperbarui sesi masuk yang sama bersamaan, dan server menganggapnya
 * sesi curian lalu mengeluarkan akunnya. Yang kedua cukup memunculkan jendela yang sudah ada.
 */
object SingleInstance {
    private var lock: FileLock? = null

    /** Diisi Main: menutup aplikasi dengan rapi. */
    @Volatile var onQuit: () -> Unit = {}
    @Volatile var onComics: () -> Unit = {}

    /** false = sudah ada yang berjalan, dan [what] sudah disampaikan kepadanya. */
    fun acquire(dir: File, what: Int = SHOW, waitMs: Long = 12_000): Boolean {
        val file = runCatching { RandomAccessFile(File(dir, "jalan.lock"), "rw") }.getOrNull() ?: return true
        val end = System.nanoTime() + waitMs * 1_000_000
        while (true) {
            lock = runCatching { file.channel.tryLock() }.getOrNull()
            if (lock != null) { listen(File(dir, PORT)); return true }
            // yang lama bisa saja sedang menutup diri (baru diperbarui): ditunggu, kecuali ia menjawab
            if (ask(dir, what) || System.nanoTime() > end) return false
            Thread.sleep(150)
        }
    }

    private fun listen(port: File) = runCatching {
        val s = ServerSocket(0, 4, InetAddress.getLoopbackAddress())
        port.writeText("${s.localPort}")
        thread(isDaemon = true, name = "tunggal") {
            while (true) runCatching {
                val what = s.accept().use { it.soTimeout = 800; val w = it.getInputStream().read(); it.getOutputStream().write(1); w }
                when (what) { SHOW -> SwingUtilities.invokeLater { WindowControl.show() }; QUIT -> onQuit(); COMICS -> onComics() }
            }.onFailure { Thread.sleep(200) }
        }
    }

    /** true = NinoNime yang sedang berjalan menjawab. */
    fun ask(dir: File, what: Int): Boolean = runCatching {
        Socket().use { s ->
            s.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), File(dir, PORT).readText().trim().toInt()), 400); s.soTimeout = 800
            s.getOutputStream().write(what); s.getInputStream().read() == 1
        }
    }.getOrDefault(false)

    /** Dipanggil begitu aplikasi mulai menutup diri, supaya yang baru dibuka tidak menunggu. */
    fun release() { runCatching { lock?.release() }; lock = null; runCatching { File(Dirs.data, PORT).delete() } }

    const val PING = 0
    const val SHOW = 1
    const val QUIT = 2
    const val COMICS = 3
    /** Adanya berkas ini juga dibaca pemasang: tandanya versi ini mengenal --keluar. */
    private const val PORT = "jalan.txt"
}
