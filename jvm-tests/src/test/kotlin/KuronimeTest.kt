import com.ninonime.app.data.source.kuronime.KuronimeCrypto
import com.ninonime.app.data.source.kuronime.KuronimeJson
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class KuronimeTest {
    private fun hex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    private fun toHex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    /** Sisi server tiruan: persis kebalikan protokol situs. */
    private fun serverReply(clientK: String, ns: String, label: String, plain: String): Triple<String, String, String> {
        val clientRaw = Base64.getUrlDecoder().decode(clientK)
        val g = KeyPairGenerator.getInstance("EC"); g.initialize(ECGenParameterSpec("secp256r1"))
        val kp = g.generateKeyPair()
        val cp = java.security.KeyFactory.getInstance("EC").generatePublic(
            java.security.spec.ECPublicKeySpec(
                java.security.spec.ECPoint(BigInteger(1, clientRaw.copyOfRange(1, 33)), BigInteger(1, clientRaw.copyOfRange(33, 65))),
                (kp.public as ECPublicKey).params,
            ),
        )
        val ka = KeyAgreement.getInstance("ECDH"); ka.init(kp.private); ka.doPhase(cp, true)
        val key = KuronimeCrypto.hkdf(ka.generateSecret(), clientRaw, "$ns-response-v1:$label".toByteArray(), 32)
        val iv = ByteArray(12).also { java.security.SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        c.updateAAD("v1:$label".toByteArray())
        val enc = Base64.getUrlEncoder().withoutPadding()
        return Triple(enc.encodeToString(KuronimeCrypto.rawPublicForTest(kp.public as ECPublicKey)), enc.encodeToString(iv), enc.encodeToString(c.doFinal(plain.toByteArray())))
    }

    @Test fun hkdfMatchesRfc5869Case1() {
        val okm = KuronimeCrypto.hkdf(hex("0b".repeat(22)), hex("000102030405060708090a0b0c"), hex("f0f1f2f3f4f5f6f7f8f9"), 42)
        assertEquals("3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865", toHex(okm))
    }

    @Test fun clientKeyIs87CharBase64Url() {
        repeat(20) {
            val k = KuronimeCrypto.newClientKey()
            assertEquals(65, k.raw.size); assertEquals(4, k.raw[0].toInt()); assertEquals(87, k.k.length)
            assertFalse(k.k.contains('=') || k.k.contains('+') || k.k.contains('/'))
        }
    }

    @Test fun roundTripDecrypts() {
        val plain = """{"url":"https://x/y/read.m3u8","expiresAt":1796842800,"isWaiting":false}"""
        repeat(10) {
            val key = KuronimeCrypto.newClientKey()
            val (k, n, c) = serverReply(key.k, "kuro", "stream", plain)
            assertEquals(plain, KuronimeCrypto.decrypt(key, "kuro", "stream", k, n, c))
        }
    }

    @Test fun wrongLabelOrNamespaceFails() {
        val key = KuronimeCrypto.newClientKey()
        val (k, n, c) = serverReply(key.k, "kuro", "stream", "{}")
        assertFailsWith<Exception> { KuronimeCrypto.decrypt(key, "kuro", "staff", k, n, c) }
        assertFailsWith<Exception> { KuronimeCrypto.decrypt(key, "web-anime", "stream", k, n, c) }
        assertFailsWith<Exception> { KuronimeCrypto.decrypt(KuronimeCrypto.newClientKey(), "kuro", "stream", k, n, c) }
    }

    private val page = """<html data-key-namespace="kuro" data-cookie-prefix="__Host-kucinghitam"><body>
<script data-page="app" type="application/json">{"component":"X","props":{"anime":[{"slug":"fool-night","title":"Fool Night","href":"/anime/fool-night","poster":"https://i/p.jpg","type":"TV","year":2026,"episodes":{"released":12,"total":12},"isOngoing":true,"views":4167}],"pagination":{"page":1,"lastPage":105,"total":2515,"basePath":"/anime","query":""},"filters":{"values":{"q":"","status":["completed"],"genre":[]}}}}</script></body></html>"""

    @Test fun parsesListPage() {
        val p = assertNotNull(KuronimeJson.props(page))
        val cards = KuronimeJson.cardsOf(p)
        assertEquals(1, cards.size)
        assertEquals("/anime/fool-night/", cards[0].seriesPath)
        assertEquals(12, cards[0].total); assertTrue(cards[0].ongoing)
        assertTrue(KuronimeJson.pager(p)!!.hasNext)
        assertEquals(listOf("completed"), KuronimeJson.filterEcho(p, "status"))
        assertEquals("kuro", KuronimeJson.keyNamespace(page))
        assertEquals("__Host-kucinghitam", KuronimeJson.cookiePrefix(page))
    }

    @Test fun episodeCardMapsToSeries() {
        val href = "/tsuihou-sareta-cheat-fuyo-majutsushi-wa-kimama-na-second-life-wo-ouka-suru-episode-10-subtitle-indonesia"
        assertEquals("/anime/tsuihou-sareta-cheat-fuyo-majutsushi-wa-kimama-na-second-life-wo-ouka-suru/", KuronimeJson.seriesPathOf(href))
        assertEquals("/anime/boruto-naruto-next-generations/", KuronimeJson.seriesPathOf("/anime/boruto-naruto-next-generations"))
    }

    @Test fun parsesStreamPlaintextFromRealCapture() {
        val plain = """{"url":"https://rr1---nl.kuroplayer.xyz/v/1/5/x/1796842800/12/b11/f-e67/read.m3u8","expiresAt":1796842800,"reason":null,"isWaiting":false,"mirrors":[{"host":"doodstream","name":"DoodStream","sources":[{"label":"1080p"}]}],"embeds":[],"blogger":{"label":"LOKALAN"}}"""
        val s = assertNotNull(KuronimeJson.streamInfo(plain))
        assertTrue(s.url.endsWith("read.m3u8")); assertFalse(s.waiting); assertEquals(1796842800L, s.expiresAt)
        assertEquals(listOf("DoodStream"), s.mirrors)
        assertEquals("", assertNotNull(KuronimeJson.streamInfo("""{"url":null,"isWaiting":true}""")).url)
    }

    @Test fun parsesPixeldrainMirrorFromRealCapture() {
        val plain = """{"url":"https://x/read.m3u8","mirrors":[{"host":"doodstream","name":"DoodStream","sources":[{"label":"720p"}]},{"host":"pixeldrain","name":"Pixeldrain","sources":[{"label":"1080p"}]}]}"""
        assertEquals(listOf("1080p"), assertNotNull(KuronimeJson.streamInfo(plain)).pixeldrain)
        assertEquals("https://pixeldrain.com/api/file/PMQ7dgeg", KuronimeJson.pixeldrainFile("""{"url":"https://pixeldrain.com/u/PMQ7dgeg?embed"}"""))
        assertEquals(null, KuronimeJson.pixeldrainFile("""{"url":"https://example.com/u/PMQ7dgeg"}"""))
    }

    @Test fun parsesEnvelope() {
        val e = assertNotNull(KuronimeJson.envelope("""{"v":1,"k":"a","n":"b","c":"c"}"""))
        assertEquals(Triple("a", "b", "c"), e)
        assertEquals(null, KuronimeJson.envelope("""{"v":1}"""))
    }

    @Test fun percentDecodeKeepsPlusAndDecodesHex() {
        assertEquals("ab+c/d==", KuronimeJson.percentDecode("ab+c%2Fd%3D%3D"))
        assertEquals("a+b", KuronimeJson.percentDecode("a+b"))
        assertEquals("100%", KuronimeJson.percentDecode("100%"))
        assertEquals("x%zz", KuronimeJson.percentDecode("x%zz"))
        assertEquals("é", KuronimeJson.percentDecode("%C3%A9"))
        assertEquals("", KuronimeJson.percentDecode(""))
    }

    @Test fun readsInertiaVersion() {
        val html = """<script data-page="app" type="application/json">{"component":"X","props":{},"url":"/","version":"abc123"}</script>"""
        assertEquals("abc123", KuronimeJson.inertiaVersion(html))
        assertEquals("", KuronimeJson.inertiaVersion(page))
        assertEquals(1, KuronimeJson.cardsOf(assertNotNull(KuronimeJson.props(page))).size)
    }
}
