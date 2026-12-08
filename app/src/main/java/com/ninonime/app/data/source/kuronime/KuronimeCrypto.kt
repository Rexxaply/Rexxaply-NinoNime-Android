package com.ninonime.app.data.source.kuronime

import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Kripto balasan terenkripsi Kuronime (`POST /api/v1/episodes/<slug>/stream`). Berkas MURNI (hanya JCA), dites di jvm-tests.
 *
 * Protokol (dibaca dari skrip situs, dikonfirmasi lewat tangkapan nyata):
 * 1. Klien membuat pasangan kunci ECDH P-256 sekali pakai; `k` = kunci publik mentah 65 byte (04‖X‖Y), base64url tanpa padding.
 * 2. Server membalas `{v:1, k:<kunci publik server>, n:<iv 12 byte>, c:<ciphertext + tag 16 byte>}`.
 * 3. Kunci AES-256 = HKDF-SHA256(ikm = rahasia ECDH, salt = kunci publik klien mentah, info = "<ns>-response-v1:<label>").
 * 4. AES-GCM(iv = n, AAD = "v1:<label>") membuka `c`; hasilnya JSON. Untuk stream: ns = `data-key-namespace` halaman ("kuro"), label = "stream".
 */
object KuronimeCrypto {
    const val LABEL_STREAM = "stream"
    const val DEFAULT_NS = "kuro"

    class ClientKey(internal val pair: KeyPair) {
        /** Kunci publik klien mentah (65 byte, diawali 0x04). */
        val raw: ByteArray = rawPublic(pair.public as ECPublicKey)
        /** Nilai `k` untuk body permintaan (87 karakter). */
        val k: String get() = b64u(raw)
    }

    fun newClientKey(): ClientKey {
        val g = KeyPairGenerator.getInstance("EC")
        g.initialize(ECGenParameterSpec("secp256r1"))
        return ClientKey(g.generateKeyPair())
    }

    /** Membuka balasan; mengembalikan teks JSON polos. Melempar galat bila format salah, label/ns salah, atau tag GCM tidak cocok. */
    fun decrypt(client: ClientKey, ns: String, label: String, k: String, n: String, c: String): String {
        val serverRaw = unb64u(k)
        require(serverRaw.size == 65 && serverRaw[0] == 4.toByte()) { "Kunci server tidak valid" }
        val iv = unb64u(n)
        require(iv.size == 12) { "IV tidak valid" }
        val priv = client.pair.private as ECPrivateKey
        val serverPub = KeyFactory.getInstance("EC").generatePublic(
            ECPublicKeySpec(
                ECPoint(BigInteger(1, serverRaw.copyOfRange(1, 33)), BigInteger(1, serverRaw.copyOfRange(33, 65))),
                priv.params,
            ),
        )
        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(priv)
        ka.doPhase(serverPub, true)
        val shared = ka.generateSecret()
        val key = hkdf(shared, client.raw, "$ns-response-v1:$label".toByteArray(Charsets.UTF_8), 32)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD("v1:$label".toByteArray(Charsets.UTF_8))
        return String(cipher.doFinal(unb64u(c)), Charsets.UTF_8)
    }

    /** HKDF-SHA256 (RFC 5869). */
    fun hkdf(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val prk = hmac(salt, ikm)
        val out = ByteArray(length)
        var t = ByteArray(0)
        var pos = 0
        var i = 1
        while (pos < length) {
            t = hmac(prk, t + info + byteArrayOf(i.toByte()))
            val n = minOf(t.size, length - pos)
            System.arraycopy(t, 0, out, pos, n)
            pos += n; i++
        }
        return out
    }

    private fun hmac(key: ByteArray, data: ByteArray): ByteArray {
        val m = Mac.getInstance("HmacSHA256")
        m.init(SecretKeySpec(if (key.isEmpty()) ByteArray(32) else key, "HmacSHA256"))
        return m.doFinal(data)
    }

    /** X9.62 tak terkompresi: 04 ‖ X(32) ‖ Y(32). */
    internal fun rawPublic(pub: ECPublicKey): ByteArray {
        val out = ByteArray(65)
        out[0] = 4
        fix32(pub.w.affineX).copyInto(out, 1)
        fix32(pub.w.affineY).copyInto(out, 33)
        return out
    }

    /** Hanya untuk tes server tiruan. */
    fun rawPublicForTest(pub: ECPublicKey): ByteArray = rawPublic(pub)

    private fun fix32(v: BigInteger): ByteArray {
        val b = v.toByteArray()
        val s = if (b.size > 32) b.copyOfRange(b.size - 32, b.size) else b
        return ByteArray(32 - s.size) + s
    }

    internal fun b64u(b: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
    internal fun unb64u(s: String): ByteArray = Base64.getUrlDecoder().decode(s.trim())
}
