package com.ninonime.desktop

import com.ninonime.app.data.cast.CastProof
import com.ninonime.app.data.cast.CastWatch
import com.ninonime.desktop.link.LinkPayload
import com.ninonime.desktop.link.LinkStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** Pemasangan HP dan isi kiriman yang datang dari jaringan. */
class LinkTest {
    private var saved: String? = null
    private var clock = 1_000L
    private fun store() = LinkStore({ saved }, { saved = it; true }) { clock }
    private val nonce = "0123456789abcdef0123"
    private fun proof(s: LinkStore, code: String) = CastProof.proof(CastProof.key(code, s.fingerprint, nonce), "hp")

    @Test fun kodeSekaliPakai() {
        val s = store(); val code = s.newCode(); val (token, back) = s.pair("HP Reza", nonce, proof(s, code))
        assertEquals(CastProof.proof(CastProof.key(code, s.fingerprint, nonce), "pc|$token"), back)
        assertEquals("HP Reza", s.allowed(token)?.name); assertNull(s.allowed("lain")); assertNull(s.allowed("")); assertFalse(s.isLive(code))
        assertFailsWith<LinkStore.Refused> { s.pair("HP lain", nonce, proof(s, code)) }
        val again = store(); assertEquals(s.fingerprint, again.fingerprint); assertNotNull(again.allowed(token))
        again.forget(again.phones.single().hash); assertNull(again.allowed(token))
    }
    @Test fun kodeHabisSetelahLimaKaliSalahAtauTigaMenit() {
        val s = store(); val code = s.newCode()
        repeat(5) { assertFailsWith<LinkStore.Refused> { s.pair("x", nonce, "00") } }
        assertFailsWith<LinkStore.Refused> { s.pair("x", nonce, proof(s, code)) }
        val next = s.newCode(); assertTrue(s.isLive(next)); clock += LinkStore.CODE_MS; assertFalse(s.isLive(next))
        assertFailsWith<LinkStore.Refused> { s.pair("x", nonce, proof(s, next)) }
    }
    @Test fun kunciAkunDicabutSaatGantiAkun() {
        val s = store(); val a = s.accountToken("u1"); assertEquals("u1", s.allowed(a)?.account)
        val b = s.accountToken("u1"); assertNull(s.allowed(a)); assertNotNull(s.allowed(b)); s.forgetAccounts("u2"); assertNull(s.allowed(b))
    }
    @Test fun kirimanDariHpDiperiksa() {
        fun baca(t: String) = LinkPayload.parse(Json.parseToJsonElement(t).jsonObject)
        val watch = CastWatch(21, "Lentera", "", "ANIME", "sumber", "", 7, 12)
        assertEquals(7, baca("""{"v":1,"title":"Lentera","url":"","watch":${watch.json()}}""").watch?.episode)
        assertEquals("https://a.b/c.m3u8", baca("""{"v":1,"url":"https://a.b/c.m3u8"}""").url)
        for (bad in listOf("""{"v":1,"url":""}""", """{"v":1,"url":"file:///c:/x"}""", """{"v":2,"url":"https://a.b"}""", """{"v":1,"url":"https://a.b","headers":{"a b":"x"}}""", """{"v":1,"url":"","watch":${watch.copy(category = "MATURE").json()}}""")) assertFailsWith<IllegalArgumentException>(bad) { baca(bad) }
    }
}
