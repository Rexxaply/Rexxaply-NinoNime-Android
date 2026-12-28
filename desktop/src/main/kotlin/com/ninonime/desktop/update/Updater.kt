package com.ninonime.desktop.update

import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.SignatureException
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * Mengecek dan mengunduh versi baru dari rilis GitHub. [base] = folder unduhan rilis, diakhiri "/".
 * update.json hanya dipercaya bila update.json.sig sah menurut [key]; pemasangnya lalu dicocokkan dengan SHA-256 di dalamnya.
 * [mine] = sidik jari dasar pemasangan ini untuk versi yang ditanyakan; "" = pakai pemasang penuh.
 */
class Updater(private val base: String, private val current: String, private val dir: File, client: OkHttpClient = OkHttpClient(), private val key: String = KEY, private val mine: (String) -> String = { "" }) {
    // 60 detik tanpa data = terputus, supaya unduhan tidak menggantung selamanya
    private val http = client.newBuilder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    @Volatile private var call: Call? = null
    /** Versi yang pemasang kecilnya tidak bisa diunduh. */
    @Volatile private var whole: String? = null

    private fun small(r: Release) = if (r.version == whole) null else r.smallFor(mine(r.version))
    /** Banyaknya yang harus diunduh untuk [r]. */
    fun size(r: Release): Long = (small(r) ?: r.setup).size
    /** Pemasang kecil [r] ternyata tidak bisa dipakai: berikutnya yang penuh. false = memang sudah yang penuh. */
    internal fun giveUpSmall(r: Release): Boolean = (small(r) != null).also { if (it) whole = r.version }

    private fun get(name: String): Response {
        val c = http.newCall(Request.Builder().url(base + name).header("Cache-Control", "no-cache").build()).also { call = it }
        val r = c.execute()
        if (r.code != 200) { r.close(); throw Refused(r.code) }
        return r
    }

    private fun bytes(name: String): ByteArray = get(name).use { r -> r.body!!.source().let { s -> s.request(LIMIT); s.buffer.readByteArray(minOf(s.buffer.size, LIMIT)) } }

    private fun signed(data: ByteArray, sig: ByteArray): Boolean {
        if (sig.size != 64) return false      // Java 17 menerima byte nol tambahan di ujungnya
        val pub = KeyFactory.getInstance("Ed25519").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(key)))
        return try { Signature.getInstance("Ed25519").run { initVerify(pub); update(data); verify(sig) } } catch (e: SignatureException) { false }
    }

    /** Rilis yang lebih baru, atau null bila sudah memakai yang terbaru. */
    fun check(): Release? {
        val info = bytes(INFO)
        if (!signed(info, bytes("$INFO.sig"))) throw Unsigned()      // sebelum isinya dibaca sama sekali
        val r = Release.parse(info.decodeToString())
        if (!newer(r.version, current)) return null
        if (!r.valid) throw IOException("info update tidak lengkap")
        return r
    }

    /** Mengunduh pemasang; berkasnya hanya dikembalikan bila ukuran dan SHA-256-nya sama dengan update.json. */
    fun download(r: Release, progress: (Float) -> Unit): File {
        dir.mkdirs()
        val little = small(r); val want = little ?: r.setup; val name = if (little != null) SMALL else SETUP
        val file = File(dir, name)
        try {
            val hash = MessageDigest.getInstance("SHA-256")
            var done = 0L
            get(name).use { res ->
                val from = res.body!!.byteStream(); val buf = ByteArray(128 * 1024)
                file.outputStream().use { to ->
                    while (true) {
                        val n = from.read(buf); if (n < 0) break
                        done += n; if (done > want.size) break
                        to.write(buf, 0, n); hash.update(buf, 0, n); progress(done.toFloat() / want.size)
                    }
                }
            }
            val sum = hash.digest().joinToString("") { "%02x".format(it) }
            if (done != want.size || !sum.equals(want.sha256, true)) throw Mismatch()
            return file
        } catch (e: Exception) { file.delete(); throw e }
    }

    fun cancel() { call?.cancel() }

    /** Membuang sisa pembaruan sebelumnya. */
    fun clean() { File(dir, SETUP).delete(); File(dir, SMALL).delete() }

    class Mismatch : IOException("file download tidak cocok dengan rilisnya")
    class Unsigned : IOException("tanda tangan update.json tidak sah")
    class Refused(code: Int) : IOException("server update membalas $code")

    companion object {
        const val SETUP = "NinoNime-Setup.exe"
        const val SMALL = "NinoNime-Update.exe"
        private const val INFO = "update.json"
        private const val LIMIT = 256L shl 10
        /** Kunci publik Ed25519 (X.509 DER, Base64). Pasangannya hanya ada di secret DESKTOP_UPDATE_SIGN_KEY; desktop.yml mencocokkan keduanya. */
        private const val KEY = "MCowBQYDK2VwAyEAy3vK7Pof5U2sIxJ1HxCvMXujRm3tbgnjaZEvpB2ky1Y="
    }
}
