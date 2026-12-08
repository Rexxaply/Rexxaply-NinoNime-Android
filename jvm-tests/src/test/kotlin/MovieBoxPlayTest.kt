import com.ninonime.app.data.source.drama.MovieBoxPlay
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class MovieBoxPlayTest {
    private fun hex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }

    @Test fun base64UrlRoundTripWithoutPadding() {
        val raw = ByteArray(65) { (it * 7).toByte() }
        val enc = MovieBoxPlay.b64u(raw)
        assertFalse(enc.contains('='), enc)
        assertFalse(enc.contains('+'), enc)
        assertFalse(enc.contains('/'), enc)
        assertContentEquals(raw, MovieBoxPlay.unb64u(enc))
    }

    @Test fun hkdfMatchesRfc5869CaseOne() {
        // RFC 5869 Test Case 1, 32 byte pertama OKM (cukup untuk AES-256 & HMAC-SHA256)
        val ikm = ByteArray(22) { 0x0b }
        val salt = byteArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12)
        val info = byteArrayOf(0xf0.toByte(), 0xf1.toByte(), 0xf2.toByte(), 0xf3.toByte(), 0xf4.toByte(), 0xf5.toByte(), 0xf6.toByte(), 0xf7.toByte(), 0xf8.toByte(), 0xf9.toByte())
        assertEquals(
            "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf",
            hex(MovieBoxPlay.hkdf(ikm, salt, info)),
        )
    }

    @Test fun canonicalSortsParamsAndDecodesValues() {
        val a = MovieBoxPlay.canonical("b=2&a=1", "kid", "rid", "1", "1700000000")
        val b = MovieBoxPlay.canonical("a=1&b=2", "kid", "rid", "1", "1700000000")
        assertContentEquals(a, b)
        // dua parameter → byte jumlah ada tepat setelah awalan 19 huruf
        assertEquals(2, a[19 + 3].toInt())
        // nilai di-percent-decode dulu (klien web memakai decodeURIComponent)
        assertContentEquals(
            MovieBoxPlay.canonical("a=x%2Fy", "k", "r", "1", "0"),
            MovieBoxPlay.canonical("a=x/y", "k", "r", "1", "0"),
        )
        // stempel waktu/request id ikut ditandatangani
        assertNotEquals(
            hex(MovieBoxPlay.canonical("a=1", "k", "r", "1", "0")),
            hex(MovieBoxPlay.canonical("a=1", "k", "r", "1", "1")),
        )
        assertFailsWith<IllegalArgumentException> { MovieBoxPlay.canonical("a=1&a=2", "k", "r", "1", "0") }
    }

    @Test fun matchesReferenceWebClientBytes() {
        // vektor dari implementasi web resmi (fe() + HMAC di chunk CEPsZ9pz.js), bukan dari kode Kotlin ini
        val search = "?subjectId=4471434228059850856&se=0&ep=0&detailPath=secrets-QKwee5pdjk5&streamSignType=1"
        val canonical = MovieBoxPlay.canonical(search, "kid-16-bytes-ok!", "AAAAAAAAAAAAAAAAAAAAAA", "1", "1700000000")
        // tanda tangan di bawah hanya cocok bila seluruh 206 byte pesan sama dengan versi web
        assertEquals(206, canonical.size)
        val keys = MovieBoxPlay.Keys(
            "kid-16-bytes-ok!", "officialmoviebox.com", ByteArray(32), ByteArray(32) { it.toByte() }, 4_000_000_000, 0,
        )
        val (headers, rid) = assertNotNull(
            MovieBoxPlay.sign(keys, "https://officialmoviebox.com/wefeed-h5api-bff/subject/play/v2$search",
                requestId = "AAAAAAAAAAAAAAAAAAAAAA", nowMs = 1_700_000_000_000),
        )
        assertEquals("AAAAAAAAAAAAAAAAAAAAAA", rid)
        assertEquals("1700000000", headers["X-Play-Timestamp"])
        assertEquals("Hm8qJtvnOosG1gSlTqkFpv9GME2PzgfIEHIfXhggSQ8", headers["X-Play-Signature"])
    }

    @Test fun bothSidesDeriveTheSameKeys() {
        val (mine, myPub) = MovieBoxPlay.clientKey()
        val (theirs, theirPub) = MovieBoxPlay.clientKey()
        val salt = ByteArray(32) { it.toByte() }
        val kid = MovieBoxPlay.b64u(ByteArray(16) { (it + 1).toByte() })
        val server = MovieBoxPlay.derive(mine, MovieBoxPlay.unb64u(theirPub), kid, salt, "officialmoviebox.com", 4_000_000_000, 3_999_000_000)
        val client = MovieBoxPlay.derive(theirs, MovieBoxPlay.unb64u(myPub), kid, salt, "officialmoviebox.com", 4_000_000_000, 3_999_000_000)
        assertNotNull(server)
        assertNotNull(client)
        assertContentEquals(server.aes, client.aes)
        assertContentEquals(server.sign, client.sign)
        assertEquals(32, server.aes.size)
        assertNotEquals(hex(server.aes), hex(server.sign), "kunci AES & HMAC harus berbeda (info HKDF beda)")
        // selisih jam server dihitung dari serverTime, bukan jam HP
        val delta = server.offsetMs - (3_999_000_000_000 - System.currentTimeMillis())
        assertTrue(delta in -5_000..5_000, "offsetMs=$delta")
    }

    @Test fun deriveRejectsBadServerKeyOrSalt() {
        val (kp, _) = MovieBoxPlay.clientKey()
        val salt = ByteArray(32)
        val kid = MovieBoxPlay.b64u(ByteArray(16))
        assertNull(MovieBoxPlay.derive(kp, ByteArray(64), kid, salt, "officialmoviebox.com", 1, 1), "panjang bukan 65")
        val notOnCurve = ByteArray(65).also { it[0] = 4 }
        assertNull(MovieBoxPlay.derive(kp, notOnCurve, kid, salt, "officialmoviebox.com", 1, 1), "titik di luar kurva")
        assertNull(MovieBoxPlay.derive(kp, ByteArray(65).also { it[0] = 4 }, kid, ByteArray(16), "officialmoviebox.com", 1, 1), "salt bukan 32 byte")
        assertNull(MovieBoxPlay.derive(kp, ByteArray(65).also { it[0] = 4 }, MovieBoxPlay.b64u(ByteArray(8)), salt, "officialmoviebox.com", 1, 1), "kid bukan 16 byte")
    }

    @Test fun signReturnsFreshHeadersAndDecryptsRoundTrip() {
        val aes = ByteArray(32) { (it * 3).toByte() }
        val keys = MovieBoxPlay.Keys("kid-16-bytes-ok!", "officialmoviebox.com", aes, ByteArray(32) { 7 }, 4_000_000_000, 0)
        val url = "https://officialmoviebox.com/wefeed-h5api-bff/subject/play/v2?subjectId=1&se=0&ep=0"
        val (h1, rid1) = assertNotNull(MovieBoxPlay.sign(keys, url))
        val (h2, rid2) = assertNotNull(MovieBoxPlay.sign(keys, url))
        assertEquals("kid-16-bytes-ok!", h1["X-Play-Key-Id"])
        assertEquals("1", h1["X-Play-Sign-Version"])
        assertEquals(rid1, h1["X-Play-Request-Id"])
        assertEquals(22, rid1.length) // 16 byte base64url tanpa padding
        assertNotEquals(rid1, rid2, "request id harus unik tiap permintaan")
        assertNotEquals(h1["X-Play-Signature"], h2["X-Play-Signature"])

        // balasan terenkripsi: AAD = [versi, kid, site, requestId]
        val plain = """{"hasResource":true,"streams":[{"resolutions":"1080"}]}"""
        val iv = ByteArray(12) { it.toByte() }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(aes, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD("""[1,"kid-16-bytes-ok!","officialmoviebox.com","$rid1"]""".toByteArray())
        val ct = cipher.doFinal(plain.toByteArray())
        val data = buildJsonObject {
            put("v", 1); put("kid", "kid-16-bytes-ok!"); put("site", "officialmoviebox.com")
            put("request_id", rid1); put("iv", MovieBoxPlay.b64u(iv)); put("ciphertext", MovieBoxPlay.b64u(ct))
        }
        val opened = MovieBoxPlay.decrypt(keys, data, rid1)
        assertNotNull(opened)
        assertEquals("true", opened["hasResource"].toString())
        assertEquals(1, (opened["streams"] as kotlinx.serialization.json.JsonArray).size)

        // kid / request id tidak cocok → null (bukan data salah)
        val wrongKid = buildJsonObject {
            put("v", 1); put("kid", "lain"); put("iv", MovieBoxPlay.b64u(iv)); put("ciphertext", MovieBoxPlay.b64u(ct))
        }
        assertNull(MovieBoxPlay.decrypt(keys, wrongKid, rid1))
        val noId = buildJsonObject {
            put("v", 1); put("kid", "kid-16-bytes-ok!"); put("iv", MovieBoxPlay.b64u(iv)); put("ciphertext", MovieBoxPlay.b64u(ct))
        }
        assertNull(MovieBoxPlay.decrypt(keys, noId, "request-lain"))
        // ciphertext rusak → null, bukan lempar
        val broken = buildJsonObject {
            put("v", 1); put("kid", "kid-16-bytes-ok!"); put("iv", MovieBoxPlay.b64u(iv))
            put("ciphertext", MovieBoxPlay.b64u(ByteArray(20) { 9 }))
        }
        assertNull(MovieBoxPlay.decrypt(keys, broken, rid1))
    }

    @Test fun plaintextSessionSkipsSigningAndExpiry() {
        val keys = MovieBoxPlay.Keys("", "officialmoviebox.com", ByteArray(0), ByteArray(0), Long.MAX_VALUE, 0, plaintext = true)
        assertNull(MovieBoxPlay.sign(keys, "https://officialmoviebox.com/x"))
        assertTrue(keys.valid(0))
        assertTrue(keys.valid(Long.MAX_VALUE - 1))
    }

    @Test fun staleKeyReasonsTriggerRenegotiation() {
        for (r in listOf("KEY_MISSING", "KEY_EXPIRED_OR_NOT_FOUND", "IP_MISMATCH")) assertTrue(MovieBoxPlay.isStaleKey(r), "$r")
        for (r in listOf(null, "", "SIGNATURE_INVALID", "PLAY_V2_REQUIRED", "TIMESTAMP_OUT_OF_RANGE")) assertFalse(MovieBoxPlay.isStaleKey(r), "$r")
    }

    @Test fun keyExpiryHonoursServerClock() {
        val live = MovieBoxPlay.Keys("k", "s", ByteArray(0), ByteArray(0), 2_000, 0)
        assertTrue(live.valid(1_000_000L))   // 1000 dtk < 2000 dtk
        assertFalse(live.valid(2_000_000L))  // sudah lewat expires_at
        // jam server 500 dtk di depan HP: sesi mati walau jam HP masih di 1600 dtk
        val skewed = MovieBoxPlay.Keys("k", "s", ByteArray(0), ByteArray(0), 2_000, 500_000)
        assertTrue(skewed.valid(1_400_000L))
        assertFalse(skewed.valid(1_600_000L))
    }

    @Test fun failTextNamesStepStatusAndReason() {
        assertEquals("Server play menolak (HTTP 403, PLAY_V2_REQUIRED)", MovieBoxPlay.failText("Server play menolak", 403, "PLAY_V2_REQUIRED"))
        assertEquals("Sesi kripto ditolak (HTTP 500)", MovieBoxPlay.failText("Sesi kripto ditolak", 500, null))
        assertEquals("Sesi kripto ditolak (SIGN_INVALID)", MovieBoxPlay.failText("Sesi kripto ditolak", 0, "SIGN_INVALID"))
        assertEquals("Sesi kripto ditolak", MovieBoxPlay.failText("Sesi kripto ditolak", null, "  "))
    }

    @Test fun failTextStripsUnsafeCharsAndTruncates() {
        val t = MovieBoxPlay.failText("X", 400, "<script>alert(1)</script>" + "a".repeat(200))
        assertFalse(t.contains('<') || t.contains('>') || t.contains('('.toString() + "1"), t)
        assertTrue(t.length < 100, t)
    }

    @Test fun detailAndPlayUrlAndJoinedIssues() {
        assertEquals("HTTP 406, Not Acceptable", MovieBoxPlay.detail(406, "Not Acceptable"))
        assertEquals("", MovieBoxPlay.detail(0, null))
        assertEquals("https://h5.x/bff/subject/play/v2?a=1&b=2", MovieBoxPlay.playUrl("https://h5.x/bff/", "a=1&b=2"))
        assertEquals(
            "Server play menolak: api: HTTP 406, Not Acceptable / web: tidak ada respons",
            MovieBoxPlay.joinIssues(listOf("api: HTTP 406, Not Acceptable", "web: tidak ada respons")),
        )
    }

    @Test fun signatureIgnoresHostAndPath() {
        // pesan kanonik hanya dari query: host API dan host web menghasilkan tanda tangan yang sama untuk request yang sama
        val keys = MovieBoxPlay.Keys("k", "s", ByteArray(32) { 1 }, ByteArray(32) { 2 }, 9_999_999_999, 0)
        val q = "subjectId=1&se=1&ep=2&detailPath=a-b&streamSignType=1"
        val a = MovieBoxPlay.sign(keys, MovieBoxPlay.playUrl("https://api.example/bff", q), "rid", 1_000_000L)!!
        val b = MovieBoxPlay.sign(keys, MovieBoxPlay.playUrl("https://web.example/wefeed-h5api-bff", q), "rid", 1_000_000L)!!
        assertEquals(a.first, b.first)
    }

    @Test fun tokenCookieMatchesBrowserFormat() {
        assertEquals("mb_token=%22eyJhbGci.abc_d-e.sig%22", MovieBoxPlay.tokenCookie(" eyJhbGci.abc_d-e.sig "))
        assertNull(MovieBoxPlay.tokenCookie(null))
        assertNull(MovieBoxPlay.tokenCookie("  "))
        assertNull(MovieBoxPlay.tokenCookie("a b"))
        assertNull(MovieBoxPlay.tokenCookie("a;b=c"))
        assertNull(MovieBoxPlay.tokenCookie("tok\r\nX: y"))
        assertEquals("application/json", MovieBoxPlay.PLAY_ACCEPT)
    }

    @Test fun fingerprintHasWebClientShape() {
        val page = "https://officialmoviebox.com/movies/raj-tilak-SVN8FpCXC98?id=1&type=/movie/detail&detailSe=1&detailEp=1&lang=en"
        val enc = MovieBoxPlay.fingerprint(page)
        assertFalse(enc.contains('='), enc)
        assertTrue(enc.all { it.isLetterOrDigit() || it == '-' || it == '_' }, enc)
        val root = Json.parseToJsonElement(String(MovieBoxPlay.unb64u(enc), Charsets.UTF_8)) as JsonObject
        assertEquals(setOf("v", "d", "url", "pId"), root.keys)
        assertEquals(1, (root["v"] as kotlinx.serialization.json.JsonPrimitive).content.toInt())
        assertEquals("ssr-movieboxId", (root["pId"] as kotlinx.serialization.json.JsonPrimitive).content)
        assertEquals(page, (root["url"] as kotlinx.serialization.json.JsonPrimitive).content)
        val d = root["d"] as JsonObject
        assertEquals(setOf("g", "h", "m", "s", "t", "l", "p", "w", "c", "a"), d.keys)
        assertEquals(setOf("b", "m", "p", "a", "t", "o", "pv"), (d["a"] as JsonObject).keys)
    }

    @Test fun fingerprintDeviceProfileIsStaticAndOnlyUrlChanges() {
        fun obj(url: String) = Json.parseToJsonElement(String(MovieBoxPlay.unb64u(MovieBoxPlay.fingerprint(url)), Charsets.UTF_8)) as JsonObject
        val a = obj("https://x/a"); val b = obj("https://x/b")
        assertEquals(a["d"], b["d"])
        assertNotEquals(a["url"], b["url"])
    }
}
