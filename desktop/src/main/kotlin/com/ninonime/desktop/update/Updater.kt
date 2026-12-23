package com.ninonime.desktop.update

import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Mengecek dan mengunduh versi baru dari rilis GitHub. [base] = folder unduhan rilis, diakhiri "/". */
class Updater(private val base: String, private val current: String, private val dir: File, client: OkHttpClient = OkHttpClient()) {
    // 60 detik tanpa data = terputus, supaya unduhan tidak menggantung selamanya
    private val http = client.newBuilder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    @Volatile private var call: Call? = null

    private fun get(name: String): Response {
        val c = http.newCall(Request.Builder().url(base + name).header("Cache-Control", "no-cache").build()).also { call = it }
        val r = c.execute()
        if (r.code != 200) { r.close(); throw IOException("server pembaruan membalas ${r.code}") }
        return r
    }

    /** Rilis yang lebih baru, atau null bila sudah memakai yang terbaru. */
    fun check(): Release? {
        val text = get("update.json").use { r -> r.body!!.source().let { s -> s.request(LIMIT); s.buffer.snapshot(minOf(s.buffer.size, LIMIT).toInt()).utf8() } }
        val r = Release.parse(text)
        if (!newer(r.version, current)) return null
        if (!r.valid) throw IOException("info pembaruan tidak lengkap")
        return r
    }

    /** Mengunduh pemasang; berkasnya hanya dikembalikan bila ukuran dan SHA-256-nya sama dengan update.json. */
    fun download(r: Release, progress: (Float) -> Unit): File {
        dir.mkdirs()
        val file = File(dir, SETUP)
        try {
            val hash = MessageDigest.getInstance("SHA-256")
            var done = 0L
            get(SETUP).use { res ->
                val from = res.body!!.byteStream(); val buf = ByteArray(128 * 1024)
                file.outputStream().use { to ->
                    while (true) {
                        val n = from.read(buf); if (n < 0) break
                        done += n; if (done > r.setup.size) break
                        to.write(buf, 0, n); hash.update(buf, 0, n); progress(done.toFloat() / r.setup.size)
                    }
                }
            }
            val sum = hash.digest().joinToString("") { "%02x".format(it) }
            if (done != r.setup.size || !sum.equals(r.setup.sha256, true)) throw Mismatch()
            return file
        } catch (e: Exception) { file.delete(); throw e }
    }

    fun cancel() { call?.cancel() }

    /** Membuang sisa pembaruan sebelumnya. */
    fun clean() { File(dir, SETUP).delete() }

    class Mismatch : IOException("berkas unduhan tidak cocok dengan rilisnya")

    companion object {
        const val SETUP = "NinoNime-Setup.exe"
        private const val LIMIT = 256L shl 10
    }
}
