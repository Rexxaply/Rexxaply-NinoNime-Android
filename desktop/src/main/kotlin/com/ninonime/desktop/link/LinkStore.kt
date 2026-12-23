package com.ninonime.desktop.link

import com.ninonime.app.data.cast.CastFound
import com.ninonime.app.data.cast.CastProof
import java.io.ByteArrayInputStream
import java.security.KeyFactory
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** HP yang boleh mengendalikan aplikasi ini. [hash] = sha256 kuncinya; kuncinya sendiri hanya ada di HP. [account] = tersambung sendiri lewat akun. */
data class LinkPhone(val name: String, val hash: String, val since: Long, val account: String = "")

/** Sertifikat aplikasi ini, daftar HP, dan kode pemasangan. [load] dan [save] = penyimpanannya. */
class LinkStore(load: () -> String?, private val save: (String) -> Boolean, private val now: () -> Long = System::currentTimeMillis) {
    private val cert: ByteArray
    private val key: ByteArray
    /** Berubah hanya lewat fungsi di sini. */
    @Volatile var phones: List<LinkPhone>; private set
    val fingerprint: String
    val id: String get() = fingerprint.take(16)

    private var code = ""
    private var codeEnd = 0L
    private var left = 0

    init {
        val o = runCatching { Json.parseToJsonElement(load().orEmpty()) as? JsonObject }.getOrNull()
        val old = runCatching { SelfCert.Pair(b64(o!!.text("cert")), b64(o.text("key"))).also { parse(it) } }.getOrNull()
        val pair = old ?: SelfCert.create()
        cert = pair.cert; key = pair.key
        // sertifikat baru = semua HP lama harus dipasangkan ulang
        phones = if (old == null) emptyList() else (o?.get("phones") as? JsonArray).orEmpty().mapNotNull { e ->
            (e as? JsonObject)?.let { LinkPhone(it.text("name"), it.text("hash"), (it["since"] as? JsonPrimitive)?.longOrNull ?: 0, it.text("account")) }?.takeIf { it.hash.length == 64 }
        }
        fingerprint = CastProof.fingerprint(cert)
        if (old == null) write(phones)
    }

    private fun b64(s: String) = Base64.getDecoder().decode(s)
    private fun JsonObject.text(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun parse(p: SelfCert.Pair) = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(p.cert)) to KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(p.key))

    fun tls(): SSLContext {
        val (c, k) = parse(SelfCert.Pair(cert, key)); val pass = CharArray(0)
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null); setKeyEntry("nn", k, pass, arrayOf(c)) }
        val km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(ks, pass) }
        return SSLContext.getInstance("TLS").apply { init(km.keyManagers, null, null) }
    }

    private fun write(l: List<LinkPhone>): Boolean = save(buildJsonObject {
        put("cert", Base64.getEncoder().encodeToString(cert)); put("key", Base64.getEncoder().encodeToString(key))
        put("phones", JsonArray(l.map { p -> buildJsonObject { put("name", p.name); put("hash", p.hash); put("since", p.since); if (p.account.isNotEmpty()) put("account", p.account) } }))
    }.toString()).also { if (it) phones = l }

    /** Kode 6 angka baru, berlaku [CODE_MS] dan [TRIES] percobaan. Hanya dibuka dari layar PC. */
    @Synchronized fun newCode(): String { code = "%06d".format(SecureRandom().nextInt(1_000_000)); codeEnd = now() + CODE_MS; left = TRIES; return code }
    @Synchronized fun cancelCode() { code = "" }
    /** Kodenya masih bisa dipakai (belum dipakai HP lain, belum habis percobaannya). */
    @Synchronized fun isLive(c: String) = c.isNotEmpty() && c == code && now() < codeEnd

    class Refused(message: String) : Exception(message)

    /** Memeriksa bukti dari HP → kunci baru untuk HP itu dan bukti balik bahwa PC juga tahu kodenya. */
    @Synchronized fun pair(name: String, nonce: String, proof: String): Pair<String, String> {
        if (nonce.length !in 16..128) throw Refused("kode salah")
        if (code.isEmpty() || now() >= codeEnd) { code = ""; throw Refused("pemasangan belum dibuka di PC") }
        left--
        val k = CastProof.key(code, fingerprint, nonce)
        if (!CastProof.same(CastProof.proof(k, "hp"), proof)) { if (left <= 0) code = ""; throw Refused("kode salah") }
        val token = newToken()
        if (!write(phones + LinkPhone(CastFound.cleanName(name), hash(token), now()))) throw Refused("gagal menyimpan")
        code = ""
        return token to CastProof.proof(k, "pc|$token")
    }

    /** Kunci untuk semua HP yang masuk dengan akun [uid]; menggantikan kunci akun sebelumnya. */
    @Synchronized fun accountToken(uid: String): String {
        val token = newToken()
        write(phones.filter { it.account.isEmpty() } + LinkPhone("HP dengan akunmu", hash(token), now(), uid))
        return token
    }

    @Synchronized fun allowed(token: String): LinkPhone? { if (token.isEmpty()) return null; val h = hash(token); return phones.firstOrNull { CastProof.same(it.hash, h) } }
    @Synchronized fun forget(hash: String) = write(phones.filter { it.hash != hash })
    @Synchronized fun forgetAccounts(keep: String) { if (phones.any { it.account.isNotEmpty() && it.account != keep }) write(phones.filter { it.account.isEmpty() || it.account == keep }) }

    companion object {
        const val CODE_MS = 180_000L
        private const val TRIES = 5
        private fun newToken() = CastProof.hex(ByteArray(32).also { SecureRandom().nextBytes(it) })
        internal fun hash(token: String) = CastProof.fingerprint(token.toByteArray())
    }
}
