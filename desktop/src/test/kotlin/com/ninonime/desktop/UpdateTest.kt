package com.ninonime.desktop

import com.ninonime.desktop.update.Updater
import com.ninonime.desktop.update.Updates
import com.ninonime.desktop.update.newer
import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.InetSocketAddress
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateTest {
    private val setup = Random(7).nextBytes(700_000)
    private val sha = MessageDigest.getInstance("SHA-256").digest(setup).joinToString("") { "%02x".format(it) }
    private val dir = Files.createTempDirectory("nn-update").toFile()

    private fun info(version: String = "2.1.20", size: Int = setup.size, sum: String = sha) = """{"version":"$version","notes":["Baru: uji"],"lain":1,"setup":{"size":$size,"sha256":"$sum"}}"""

    private fun served(json: String, file: ByteArray = setup, code: Int = 200, test: (Updater) -> Unit) {
        val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        fun serve(path: String, body: ByteArray) = s.createContext(path) { x -> x.sendResponseHeaders(code, body.size.toLong()); x.responseBody.use { it.write(body) } }
        serve("/r/update.json", json.toByteArray()); serve("/r/${Updater.SETUP}", file)
        s.start()
        try { test(Updater("http://127.0.0.1:${s.address.port}/r/", "2.1.19", dir)) } finally { s.stop(0) }
    }

    @Test fun `versi dibandingkan angka demi angka`() {
        assertTrue(newer("2.1.10", "2.1.9")); assertTrue(newer("2.2", "2.1.99")); assertFalse(newer("2.1.9", "2.1.9")); assertFalse(newer("2.1.9", "2.1.10"))
        assertFalse(newer("2.1.0", "2.1")); assertFalse(newer("abc", "1")); assertFalse(newer("3.-1", "2")); assertFalse(newer("", "2"))
    }

    @Test fun `versi baru ditemukan lalu terunduh utuh`() = served(info()) { u ->
        val r = u.check()!!; val parts = mutableListOf<Float>()
        assertContentEquals(setup, u.download(r) { parts += it }.readBytes())
        assertEquals(1f, parts.last()); assertEquals(parts.sorted(), parts)
        u.clean(); assertEquals(0, dir.list()!!.size)
    }

    @Test fun `versi sama atau lebih lama tidak ditawarkan`() { served(info("2.1.19")) { assertNull(it.check()) }; served(info("2.1.3")) { assertNull(it.check()) } }

    @Test fun `berkas yang tidak cocok tidak pernah dipasang`() {
        served(info(), file = setup.copyOf().also { it[5] = (it[5] + 1).toByte() }) { u -> assertFailsWith<Updater.Mismatch> { u.download(u.check()!!) {} } }
        served(info(), file = setup.copyOf(1000)) { u -> assertFailsWith<Updater.Mismatch> { u.download(u.check()!!) {} } }
        served(info(), file = setup + setup) { u -> assertFailsWith<Updater.Mismatch> { u.download(u.check()!!) {} } }
        assertEquals(0, dir.list()!!.size)
    }

    @Test fun `info rusak atau server menolak dianggap gagal`() {
        served(info(sum = "abc")) { assertFailsWith<IOException> { it.check() } }; served(info(size = 0)) { assertFailsWith<IOException> { it.check() } }
        served(info(), code = 404) { assertFailsWith<IOException> { it.check() } }; served("bukan json") { assertFailsWith<Exception> { it.check() } }
    }

    @Test fun `Nanti menunda empat jam, versi yang lebih baru langsung ditawarkan`() {
        val t = 1_000_000_000L
        assertTrue(Updates.due("2.1.20", null, 0, t)); assertFalse(Updates.due("2.1.20", "2.1.20", t, t + 60_000)); assertTrue(Updates.due("2.1.21", "2.1.20", t, t + 60_000))
        assertTrue(Updates.due("2.1.20", "2.1.20", t, t + Updates.REMIND)); assertTrue(Updates.due("2.1.20", "2.1.20", t, t - 5))
    }
}
