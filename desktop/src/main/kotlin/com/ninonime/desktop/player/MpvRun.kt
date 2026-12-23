package com.ninonime.desktop.player

import com.ninonime.app.data.ApiError
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Menjalankan mpv bawaan sebagai pengolah satu berkas lokal, tanpa jendela dan tanpa pengaturan pengguna. */
internal object MpvRun {
    private val PLAIN = listOf("--no-config", "--load-scripts=no", "--ytdl=no", "--really-quiet", "--sid=no", "--demuxer=lavf")
    val ready: Boolean get() = PlayerFiles.mpv != null

    /** true bila selesai dengan baik dalam [seconds]; dibatalkan = prosesnya ikut dihentikan. */
    suspend fun run(seconds: Int, args: List<String>, f: File): Boolean = withContext(Dispatchers.IO) {
        val bin = PlayerFiles.mpv ?: throw ApiError("Pengolah video dan suara tidak ditemukan. Pasang ulang NinoNime.")
        val p = ProcessBuilder(listOf(bin.path) + PLAIN + args + listOf("--", f.absolutePath)).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        try {
            val end = System.nanoTime() + seconds * 1_000_000_000L
            while (p.isAlive) { coroutineContext.ensureActive(); if (System.nanoTime() > end) return@withContext false; delay(40) }
            p.exitValue() == 0
        } finally { p.destroyForcibly() }
    }

    /** Isi catatan mpv sesudah menjalankan [args], untuk membaca keterangan berkasnya. */
    suspend fun log(seconds: Int, args: List<String>, f: File): String {
        val log = File.createTempFile("periksa", ".txt", PlayerFiles.work)
        try { run(seconds, args + "--log-file=${log.path}", f); return withContext(Dispatchers.IO) { log.readText() } } finally { log.delete() }
    }
}
