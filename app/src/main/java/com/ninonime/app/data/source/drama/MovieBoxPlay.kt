package com.ninonime.app.data.source.drama

import java.math.BigInteger
import java.net.URLDecoder
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.SecureRandom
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.contentOrNull

/**
 * Protokol `/subject/play/v2` MovieBox: satu kali negosiasi kunci ECDH (P-256) lewat `/play/crypto/session`, lalu tiap
 * permintaan play membawa header tanda tangan HMAC-SHA256 dan balasannya didekripsi AES-256-GCM.
 *
 * Alur (meniru klien web resmi):
 * 1. kirim kunci publik ECDH kita → server membalas `kid` (16 byte), `salt` (32 byte), kunci publiknya, dan `expires_at`;
 * 2. HKDF-SHA256 dari rahasia bersama menghasilkan kunci AES (info `["wefeed-play",1,kid,site]`) dan kunci HMAC
 *    (info `["wefeed-play-sign",1,kid,site]`);
 * 3. tanda tangan = HMAC atas `"wefeed-play-sign-v1"` + jumlah parameter + parameter query terurut (panjang+isi) + `kid`,
 *    `requestId`, versi, dan stempel waktu — dikirim sebagai `X-Play-*`;
 * 4. `data` balasan berisi `iv` + `ciphertext` base64url; AAD = `[1,kid,site,requestId]`.
 *
 * Murni JCA (tanpa Android/OkHttp) supaya bisa diuji `jvm-tests`; panggilan HTTP-nya ada di [MovieBoxFetch].
 */
internal object MovieBoxPlay {
    /** Versi protokol kripto & versi tanda tangan yang dipakai server saat ini. */
    const val VERSION = 1
    const val SIGN_VERSION = "1"

    private const val SIGN_PREFIX = "wefeed-play-sign-v1"
    private const val INFO_DATA = "wefeed-play"
    private const val INFO_SIGN = "wefeed-play-sign"
    private const val KEY_TTL_MARGIN_MS = 10_000L

    private val rnd = SecureRandom()

    /**
     * Kunci sesi hasil negosiasi. [plaintext] = server meminta mode tanpa tanda tangan (tidak ada kunci);
     * [offsetMs] = selisih jam server terhadap jam HP (dipakai stempel waktu tanda tangan).
     */
    class Keys(
        val kid: String, val site: String, val aes: ByteArray, val sign: ByteArray,
        val expiresAtSec: Long, val offsetMs: Long, val plaintext: Boolean = false,
    ) {
        /** Sesi masih bisa dipakai: mode plaintext selalu, mode terenkripsi sampai 10 detik sebelum kedaluwarsa. */
        fun valid(nowMs: Long = System.currentTimeMillis()): Boolean =
            plaintext || nowMs + offsetMs < expiresAtSec * 1000 - KEY_TTL_MARGIN_MS
    }

    /** Pasangan kunci ECDH P-256 baru + kunci publik mentah base64url (`0x04 || X || Y`, 65 byte). */
    fun clientKey(): Pair<KeyPair, String> {
        val gen = KeyPairGenerator.getInstance("EC")
        gen.initialize(ECGenParameterSpec("secp256r1"))
        val kp = gen.generateKeyPair()
        return kp to b64u(rawPublic(kp))
    }

    /**
     * Turunkan kunci sesi dari rahasia ECDH. null bila kunci server tidak wajar (bukan titik P-256 mentah) atau `kid` cacat.
     */
    fun derive(
        kp: KeyPair, serverPub: ByteArray, kid: String, salt: ByteArray, site: String,
        expiresAtSec: Long, serverTimeSec: Long, nowMs: Long = System.currentTimeMillis(),
    ): Keys? {
        if (serverPub.size != 65 || serverPub[0] != 4.toByte()) return null
        if (salt.size != 32 || runCatching { unb64u(kid).size }.getOrNull() != 16) return null
        return runCatching {
            val params = (kp.public as ECPublicKey).params
            val point = ECPoint(
                BigInteger(1, serverPub.copyOfRange(1, 33)),
                BigInteger(1, serverPub.copyOfRange(33, 65)),
            )
            val pub = KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(point, params))
            val ka = KeyAgreement.getInstance("ECDH")
            ka.init(kp.private)
            ka.doPhase(pub, true)
            val shared = ka.generateSecret()
            Keys(
                kid = kid, site = site,
                aes = hkdf(shared, salt, info(INFO_DATA, kid, site)),
                sign = hkdf(shared, salt, info(INFO_SIGN, kid, site)),
                expiresAtSec = expiresAtSec, offsetMs = serverTimeSec * 1000 - nowMs,
            )
        }.getOrNull()
    }

    /**
     * Header tanda tangan untuk [url]. @return header + `requestId` (yang harus dipakai saat mendekripsi balasan),
     * atau null untuk sesi plaintext (tanpa header). [requestId]/[nowMs] hanya untuk uji deterministik.
     */
    fun sign(
        keys: Keys, url: String,
        requestId: String = b64u(ByteArray(16).also { rnd.nextBytes(it) }),
        nowMs: Long = System.currentTimeMillis(),
    ): Pair<Map<String, String>, String>? {
        if (keys.plaintext) return null
        val ts = ((nowMs + keys.offsetMs) / 1000).toString()
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(keys.sign, "HmacSHA256"))
        val signature = b64u(mac.doFinal(canonical(url.substringAfter('?', ""), keys.kid, requestId, SIGN_VERSION, ts)))
        return mapOf(
            "X-Play-Key-Id" to keys.kid,
            "X-Play-Request-Id" to requestId,
            "X-Play-Sign-Version" to SIGN_VERSION,
            "X-Play-Timestamp" to ts,
            "X-Play-Signature" to signature,
        ) to requestId
    }

    /**
     * Pesan yang ditandatangani: `"wefeed-play-sign-v1"`, jumlah parameter (4 byte big-endian), tiap parameter
     * (panjang 4 byte + isi, nama dulu lalu nilai) terurut menurut nama, lalu `kid`, `requestId`, versi, stempel waktu.
     */
    fun canonical(query: String, kid: String, requestId: String, version: String, ts: String): ByteArray {
        val pairs = ArrayList<Pair<String, String>>()
        val names = HashSet<String>()
        for (raw in query.removePrefix("?").split('&')) {
            if (raw.isEmpty()) continue
            val eq = raw.indexOf('=')
            val name = decode(if (eq < 0) raw else raw.substring(0, eq))
            val value = decode(if (eq < 0) "" else raw.substring(eq + 1))
            if (!names.add(name)) throw IllegalArgumentException("INVALID_SIGN_QUERY: $name")
            pairs += name to value
        }
        pairs.sortBy { it.first }
        val out = java.io.ByteArrayOutputStream()
        out.write(SIGN_PREFIX.toByteArray(Charsets.UTF_8))
        out.write(u32(pairs.size))
        for ((name, value) in pairs) {
            out.write(prefixed(name)); out.write(prefixed(value))
        }
        out.write(prefixed(kid)); out.write(prefixed(requestId))
        out.write(prefixed(version)); out.write(prefixed(ts))
        return out.toByteArray()
    }

    /** `data` balasan → JSON asli (setelah AES-GCM). null bila versi/kid/requestId tidak cocok atau autentikasi gagal. */
    fun decrypt(keys: Keys, data: JsonObject, requestId: String): JsonObject? {
        if (keys.plaintext) return data
        if (data.text("v")?.toIntOrNull() != VERSION) return null
        if (data.text("kid") != keys.kid) return null
        if ((data.text("request_id") ?: requestId) != requestId) return null
        val iv = runCatching { unb64u(data.text("iv").orEmpty()) }.getOrNull() ?: return null
        val cipher = runCatching { unb64u(data.text("ciphertext").orEmpty()) }.getOrNull() ?: return null
        if (iv.size != 12 || cipher.size < 16) return null
        // AAD = [versi, kid, site, requestId]; site dari sesi, dengan cadangan nilai di balasan bila server memakai yang lain
        for (site in listOf(keys.site, data.text("site")).filterNotNull().distinct()) {
            open(keys, iv, cipher, site, requestId)?.let { return it }
        }
        return null
    }

    private fun open(keys: Keys, iv: ByteArray, cipher: ByteArray, site: String, requestId: String): JsonObject? =
        runCatching {
            val aad = buildJsonArray { add(VERSION); add(keys.kid); add(site); add(requestId) }
                .toString().toByteArray(Charsets.UTF_8)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, SecretKeySpec(keys.aes, "AES"), GCMParameterSpec(128, iv))
            c.updateAAD(aad)
            json.parseToJsonElement(String(c.doFinal(cipher), Charsets.UTF_8)) as? JsonObject
        }.getOrNull()

    /** Sesi perlu dinegosiasi ulang (kunci hilang/basi atau IP berubah) — permintaan diulang sekali dengan kunci baru. */
    fun isStaleKey(reason: String?): Boolean =
        reason == "KEY_MISSING" || reason == "KEY_EXPIRED_OR_NOT_FOUND" || reason == "IP_MISMATCH"

    /**
     * Teks galat yang dibaca pengguna/pengembang saat satu langkah play gagal: langkah, kode HTTP, dan alasan dari server
     * (`reason`, lalu `message`). Hanya karakter aman & dipotong supaya tidak membocorkan isi balasan yang panjang.
     */
    fun failText(step: String, http: Int?, reason: String?): String {
        val d = detail(http, reason)
        return if (d.isEmpty()) step else "$step ($d)"
    }

    /** "HTTP 406, Not Acceptable" — kode HTTP (bila ada) + alasan yang sudah dibersihkan; kosong bila keduanya tak ada. */
    fun detail(http: Int?, reason: String?): String {
        val why = reason?.filter { it.isLetterOrDigit() || it in " _-.:" }?.trim()?.take(60).orEmpty()
        return listOfNotNull(http?.takeIf { it > 0 }?.let { "HTTP $it" }, why.takeIf { it.isNotEmpty() }).joinToString(", ")
    }

    /**
     * Header `Cookie` seperti browser: `mb_token=%22<JWT>%22` (nilai dibungkus tanda kutip ter-encode). null bila token kosong atau
     * memuat karakter di luar set JWT (huruf, angka, `.`, `_`, `-`) supaya tidak menyisipkan karakter aneh ke header.
     */
    fun tokenCookie(token: String?): String? {
        val t = token?.trim().orEmpty()
        if (t.isEmpty() || !t.all { it.isLetterOrDigit() && it.code < 128 || it == '.' || it == '_' || it == '-' }) return null
        return "mb_token=%22$t%22"
    }

    /** Pengenal halaman yang dilaporkan klien web asli di `X-Play-Fingerprint` (tetap untuk semua halaman tonton). */
    const val FINGERPRINT_PAGE_ID = "ssr-movieboxId"

    /**
     * Isi `d` fingerprint: profil perangkat statis yang SELARAS dengan `User-Agent` aplikasi (Chrome 131 Android) — klien web asli
     * mengirim struktur yang sama dengan nilai browser desktopnya. Sama di setiap permintaan; hanya `url` yang berganti.
     */
    private fun deviceProfile(): JsonObject = buildJsonObject {
        put("g", buildJsonArray { add("Google Inc. (Qualcomm)"); add("ANGLE (Qualcomm, Adreno (TM) 740, OpenGL ES 3.2)") })
        put("h", 8); put("m", 8)
        put("s", buildJsonArray { add(412); add(915) })
        put("t", "Asia/Jakarta")
        put("l", buildJsonArray { add("en-US"); add("en") })
        put("p", "Linux armv8l")
        put("w", false)
        put("c", buildJsonArray { add("kqQ0n2cYb3p8Rk1xTzV5mW9aLsHdE4uJfGyBvCiOtNA"); add(true) })
        put("a", buildJsonObject {
            put("b", buildJsonArray {
                add(buildJsonArray { add("Chromium"); add("131") })
                add(buildJsonArray { add("Not_A Brand"); add("24") })
                add(buildJsonArray { add("Google Chrome"); add("131") })
            })
            put("m", true); put("p", "Android"); put("a", ""); put("t", ""); put("o", "K"); put("pv", "14.0.0")
        })
    }

    /**
     * Nilai header `X-Play-Fingerprint`: base64url tanpa padding dari `{"v":1,"d":{…},"url":<Referer>,"pId":"ssr-movieboxId"}`.
     * [pageUrl] harus sama persis dengan header `Referer` permintaan play (halaman tonton judul/episode yang diputar).
     */
    fun fingerprint(pageUrl: String): String {
        val json = buildJsonObject {
            put("v", 1); put("d", deviceProfile()); put("url", pageUrl); put("pId", FINGERPRINT_PAGE_ID)
        }.toString()
        return b64u(json.toByteArray(Charsets.UTF_8))
    }

    /** Header `Accept` persis seperti klien web untuk `play/v2` (server membalas 406 bila daftar Accept-nya lain). */
    const val PLAY_ACCEPT = "application/json"

    /** URL `play/v2` di bawah [base] (tanpa garis miring akhir); [query] sudah ter-encode. Tanda tangan hanya memakai query, bukan host. */
    fun playUrl(base: String, query: String): String = "${base.trimEnd('/')}/subject/play/v2?$query"

    /** Gabungan alasan per host untuk satu pesan galat, mis. "Server play menolak: api: HTTP 406, Not Acceptable / web: HTTP 403". */
    fun joinIssues(notes: List<String>): String = "Server play menolak: " + notes.joinToString(" / ")

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    // ------------------------------------------------------------------------------------------------ kripto dasar
    /** HKDF-SHA256 (RFC 5869) satu blok = 32 byte, cukup untuk AES-256 maupun kunci HMAC-SHA256. */
    fun hkdf(ikm: ByteArray, salt: ByteArray, info: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(salt, "HmacSHA256"))
        val prk = mac.doFinal(ikm)
        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        mac.update(info)
        mac.update(1)
        return mac.doFinal()
    }

    private fun info(kind: String, kid: String, site: String): ByteArray =
        buildJsonArray { add(kind); add(VERSION); add(kid); add(site) }.toString().toByteArray(Charsets.UTF_8)

    private fun rawPublic(kp: KeyPair): ByteArray {
        val w = (kp.public as ECPublicKey).w
        val out = ByteArray(65)
        out[0] = 4
        fixed(w.affineX, 32).copyInto(out, 1)
        fixed(w.affineY, 32).copyInto(out, 33)
        return out
    }

    /** Bilangan besar → tepat [size] byte big-endian (bit tanda BigInteger dibuang, sisi kiri diisi nol). */
    private fun fixed(v: BigInteger, size: Int): ByteArray {
        val raw = v.toByteArray()
        val tail = if (raw.size > size) raw.copyOfRange(raw.size - size, raw.size) else raw
        val out = ByteArray(size)
        tail.copyInto(out, size - tail.size)
        return out
    }

    private fun u32(n: Int): ByteArray = byteArrayOf(
        (n ushr 24).toByte(), (n ushr 16).toByte(), (n ushr 8).toByte(), n.toByte(),
    )

    private fun prefixed(s: String): ByteArray {
        val body = s.toByteArray(Charsets.UTF_8)
        val out = ByteArray(4 + body.size)
        u32(body.size).copyInto(out)
        body.copyInto(out, 4)
        return out
    }

    private fun decode(raw: String): String =
        URLDecoder.decode(raw.replace('+', ' '), "UTF-8")

    fun b64u(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    fun unb64u(s: String): ByteArray = Base64.getUrlDecoder().decode(s)

    private fun JsonObject.text(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
}
