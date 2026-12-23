package com.ninonime.desktop.link

import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Sertifikat buatan sendiri untuk server di jaringan rumah. HP tidak memeriksa penerbitnya, melainkan sidik jarinya (lihat pc/PROTOKOL.md). */
internal object SelfCert {
    class Pair(val cert: ByteArray, val key: ByteArray)

    fun create(name: String = "NinoNime Desktop"): Pair {
        val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val algo = seq(oid(1, 2, 840, 10045, 4, 3, 2))       // ecdsa-with-SHA256
        val who = seq(der(0x31, seq(oid(2, 5, 4, 3), der(0x0c, name.toByteArray()))))
        val now = Instant.now()
        val body = seq(
            der(0xa0, int(BigInteger.TWO)), int(BigInteger(120, SecureRandom()).setBit(100)), algo, who,
            seq(time(now.minusSeconds(86_400)), time(now.plusSeconds(30L * 365 * 86_400))), who, keys.public.encoded,
        )
        val sign = Signature.getInstance("SHA256withECDSA").run { initSign(keys.private); update(body); sign() }
        return Pair(seq(body, algo, der(0x03, byteArrayOf(0) + sign)), keys.private.encoded)
    }

    private fun der(tag: Int, body: ByteArray): ByteArray = ByteArrayOutputStream().apply {
        write(tag)
        val n = body.size
        when { n < 128 -> write(n); n < 256 -> { write(0x81); write(n) }; else -> { write(0x82); write(n shr 8); write(n) } }
        write(body)
    }.toByteArray()

    private fun seq(vararg parts: ByteArray) = der(0x30, parts.fold(ByteArray(0)) { a, b -> a + b })
    private fun int(v: BigInteger) = der(0x02, v.toByteArray())

    private fun oid(vararg n: Int): ByteArray {
        val out = ByteArrayOutputStream().apply { write(n[0] * 40 + n[1]) }
        for (v in n.drop(2)) { var s = 28; while (s > 0 && v shr s == 0) s -= 7; while (s >= 0) { out.write((v shr s and 0x7f) or if (s > 0) 0x80 else 0); s -= 7 } }
        return der(0x06, out.toByteArray())
    }

    /** Aturan X.509: sampai 2049 memakai UTCTime, sesudahnya GeneralizedTime. */
    private fun time(t: Instant): ByteArray {
        val z = t.atOffset(ZoneOffset.UTC)
        return if (z.year < 2050) der(0x17, DateTimeFormatter.ofPattern("yyMMddHHmmss'Z'").format(z).toByteArray()) else der(0x18, DateTimeFormatter.ofPattern("yyyyMMddHHmmss'Z'").format(z).toByteArray())
    }
}
