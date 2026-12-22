package com.ninonime.desktop

import com.ninonime.app.data.ApiError
import com.ninonime.app.data.PcLoginCode
import com.ninonime.desktop.ui.auth.columnOf
import com.ninonime.desktop.ui.auth.scan.PcLoginApi
import com.ninonime.desktop.ui.auth.scan.PcSecret
import com.ninonime.desktop.ui.auth.scan.ScanFlow
import com.ninonime.desktop.ui.auth.scan.ScanState
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScanFlowTest {
    private class Fake(private val answers: List<String>, private val startError: Exception? = null, private val openError: Exception? = null) : PcLoginApi {
        val hashes = mutableListOf<String>(); var opened: Pair<String, String>? = null; private var i = 0
        override suspend fun start(hash: String): String { startError?.let { throw it }; hashes += hash; return "ABCD234" + ('2' + hashes.size) }
        override suspend fun state(code: String, secret: String): String { val a = answers[i++ % answers.size]; if (a == "putus") throw ApiError("putus"); return a }
        override suspend fun open(code: String, secret: String) { openError?.let { throw it }; opened = code to secret }
    }
    private fun run(f: Fake) = ScanFlow(f, 1).also { runBlocking { it.run() } }

    @Test fun `disetujui langsung masuk dengan rahasia yang sama`() {
        val f = Fake(listOf("wait", "putus", "seen", "ok")); run(f)
        assertEquals("ABCD2343", f.opened!!.first); assertEquals(1, f.hashes.size)
        assertEquals(f.hashes[0], java.security.MessageDigest.getInstance("SHA-256").digest(f.opened!!.second.toByteArray()).joinToString("") { "%02x".format(it) })
    }

    @Test fun `ditolak tidak membuka apa pun`() { val f = Fake(listOf("seen", "no")); assertEquals("Ditolak di HP", (run(f).state as ScanState.Stopped).title); assertNull(f.opened) }

    @Test fun `kode lewat waktu diganti lalu berhenti`() { val f = Fake(listOf("old")); assertTrue((run(f).state as ScanState.Stopped).retry); assertEquals(ScanFlow.ROUNDS, f.hashes.toSet().size) }

    @Test fun `server belum dipasang tidak menawarkan coba lagi`() = assertFalse((run(Fake(listOf("wait"), startError = ApiError("x", 404))).state as ScanState.Stopped).retry)

    @Test fun `gagal membuka memberi tahu`() = assertEquals("Pindai lagi.", (run(Fake(listOf("ok"), openError = ApiError("Pindai lagi.", 400))).state as ScanState.Stopped).text)

    @Test fun `kode dibaca dari QR dan ketikan`() {
        assertEquals("ABCD2345", PcLoginCode.parse(PcLoginCode.qr("ABCD2345"))); assertEquals("ABCD2345", PcLoginCode.parse(" abcd-2345 ")); assertEquals("ABCD-2345", PcLoginCode.pretty("ABCD2345"))
        for (bad in listOf("", "ABCD234", "ABCD0145", "https://contoh.com/ABCD2345", "ninonime://u/ABCD2345")) assertNull(PcLoginCode.parse(bad), bad)
        assertNotEquals(PcSecret().value, PcSecret().value); assertEquals(64, PcSecret().value.length)
    }

    @Test fun `sampul bersebelahan tidak kembar`() { val c = List(20) { "$it" }; val a = columnOf(c, 0, 6); assertTrue(a.zip(columnOf(c, 1, 6)).all { it.first != it.second }) }
}
