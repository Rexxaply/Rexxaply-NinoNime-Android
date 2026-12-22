package com.ninonime.app.data.cast

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/* Bagian murni dari Cast ke PC (tanpa API Android, diuji jvm-tests). Protokol: pc/PROTOKOL.md. */

private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
private fun JsonObject.l(k: String) = (this[k] as? JsonPrimitive)?.longOrNull ?: 0L

/** PC yang menjawab pencarian di WiFi. [id] = awal sidik jari sertifikatnya. */
data class CastFound(val id: String, val name: String, val host: String, val port: Int) {
    companion object {
        private val ID = Regex("[0-9a-f]{16}")

        /** Jawaban datang dari jaringan: bentuk yang tidak dikenal diabaikan (null). */
        fun parse(raw: String, host: String): CastFound? {
            val o = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
            val id = o.s("id"); val port = (o["port"] as? JsonPrimitive)?.intOrNull ?: 0
            if (!ID.matches(id) || port !in 1..65535) return null
            return CastFound(id, cleanName(o.s("name")), host, port)
        }

        fun cleanName(s: String): String = s.filter { it >= ' ' && it != '\u007f' }.trim().take(60).ifEmpty { "PC" }
    }
}

/** PC yang sudah dipasangkan. [fp] = SHA-256 sertifikat (hex), [token] = kunci milik HP ini. */
data class CastPc(val id: String, val name: String, val host: String, val port: Int, val fp: String, val token: String) {
    fun json(): JsonObject = buildJsonObject { put("id", id); put("name", name); put("host", host); put("port", port); put("fp", fp); put("token", token) }

    companion object {
        fun parseList(raw: String?): List<CastPc> =
            (runCatching { Json.parseToJsonElement(raw.orEmpty()) as? JsonArray }.getOrNull()).orEmpty().mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull null
                CastPc(o.s("id"), o.s("name"), o.s("host"), o.l("port").toInt(), o.s("fp"), o.s("token"))
                    .takeIf { it.id.isNotEmpty() && it.fp.length == 64 && it.token.isNotEmpty() && it.port in 1..65535 }
            }
        fun toJson(l: List<CastPc>): String = JsonArray(l.map { it.json() }).toString()
    }
}

/** Keadaan pemutaran di PC. */
data class CastState(val state: String, val castId: Long, val posMs: Long, val durMs: Long, val volume: Int, val error: String, val http: Int) {
    companion object {
        fun parse(o: JsonObject) = CastState(o.s("state"), o.l("cast_id"), o.l("pos_ms"), o.l("dur_ms"), o.l("volume").toInt().coerceIn(0, 100), o.s("error"), o.l("http").toInt())
    }
}

/** Pembuktian kode pemasangan; hasilnya harus sama persis dengan pc/cast/pair.go. */
object CastProof {
    private const val ROUNDS = 200_000

    fun key(code: String, fp: String, nonce: String): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(code.toCharArray(), "ninonime-cast|$fp|$nonce".toByteArray(), ROUNDS, 256)).encoded

    fun proof(key: ByteArray, msg: String): String =
        hex(Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(msg.toByteArray()))

    fun same(a: String, b: String): Boolean = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())
    fun fingerprint(der: ByteArray): String = hex(MessageDigest.getInstance("SHA-256").digest(der))
    fun hex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }
}

/** Menerjemahkan galat jaringan ke PC supaya jelas harus memeriksa apa. */
object CastErrors {
    /** Sambungan TCP belum terbentuk: belum ada yang terkirim. */
    fun beforeSend(e: Throwable): Boolean = when (e) {
        is java.net.ConnectException, is java.net.NoRouteToHostException -> true
        is java.net.SocketTimeoutException -> e.message.orEmpty().contains("connect", true)
        is java.net.SocketException -> e.message.orEmpty().let { it.contains("EPERM") || it.contains("Binding", true) }
        else -> false
    }

    fun text(e: Throwable, host: String): String = when {
        beforeSend(e) -> "PC terlihat, tapi sambungannya ditahan ($host). Biasanya firewall Windows: pasang ulang NinoNime PC dan izinkan."
        e is javax.net.ssl.SSLException -> "Sambungan aman ke PC gagal: ${e.message.orEmpty().take(120)}"
        e is java.net.SocketTimeoutException -> "PC terlalu lama menjawab. Coba lagi."
        else -> "PC tidak bisa dihubungi: ${e.javaClass.simpleName} ${e.message.orEmpty().take(120)}".trim()
    }
}
