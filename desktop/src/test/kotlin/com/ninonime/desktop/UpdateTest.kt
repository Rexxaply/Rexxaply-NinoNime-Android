package com.ninonime.desktop

import com.ninonime.desktop.update.Release
import com.ninonime.desktop.update.Updater
import com.ninonime.desktop.update.Updates
import com.ninonime.desktop.update.fetch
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
import kotlinx.coroutines.runBlocking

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

    /** Rilis berganti dari [old] ke 2.1.21 setelah update.json diminta sebanyak [after] kali. */
    private fun replaced(after: Int, test: suspend (Updater, Release) -> Unit) {
        val fresh = Random(9).nextBytes(500_000); val freshSha = MessageDigest.getInstance("SHA-256").digest(fresh).joinToString("") { "%02x".format(it) }
        var asked = 0
        val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        fun serve(path: String, body: () -> ByteArray) = s.createContext(path) { x -> val b = body(); x.sendResponseHeaders(200, b.size.toLong()); x.responseBody.use { it.write(b) } }
        serve("/r/update.json") { (if (asked++ < after) info() else info("2.1.21", fresh.size, freshSha)).toByteArray() }; serve("/r/${Updater.SETUP}") { fresh }
        s.start()
        try { runBlocking { test(Updater("http://127.0.0.1:${s.address.port}/r/", "2.1.19", dir), Release.parse(info())) } } finally { s.stop(0) }
    }

    @Test fun `rilis yang berganti sebelum Update ditekan tetap terpasang`() = replaced(0) { u, old ->
        val seen = mutableListOf<String>()
        assertEquals(500_000, u.fetch(old, 1, { seen += it.version }) {}.length()); assertEquals(listOf("2.1.21"), seen)
    }

    @Test fun `rilis yang berganti di tengah unduhan diulang sekali`() = replaced(1) { u, old ->
        val seen = mutableListOf<String>()
        assertEquals(500_000, u.fetch(old, 1, { seen += it.version }) {}.length()); assertEquals(listOf("2.1.21"), seen)
    }

    @Test fun `berkas rusak tetap ditolak setelah dicek ulang`() = replaced(99) { u, old ->
        assertFailsWith<Updater.Mismatch> { u.fetch(old, 1) {} }; assertEquals(0, dir.list()!!.size)
    }

    /** Rilis dengan pemasang kecil [little] untuk dasar "abc"; [there] = berkasnya memang ada di server. */
    private fun withSmall(mine: String, there: Boolean = true, little: ByteArray = Random(3).nextBytes(40_000), test: suspend (Updater, Release) -> Unit) {
        val sum = MessageDigest.getInstance("SHA-256").digest(little).joinToString("") { "%02x".format(it) }
        val json = info().dropLast(1) + ""","small":{"size":${little.size},"sha256":"$sum","base":"abc"}}"""
        val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        fun serve(path: String, body: ByteArray, code: Int = 200) = s.createContext(path) { x -> x.sendResponseHeaders(code, body.size.toLong()); x.responseBody.use { it.write(body) } }
        serve("/r/update.json", json.toByteArray()); serve("/r/${Updater.SETUP}", setup); serve("/r/${Updater.SMALL}", little, if (there) 200 else 404)
        s.start()
        try { runBlocking { val u = Updater("http://127.0.0.1:${s.address.port}/r/", "2.1.19", dir) { v -> if (v == "2.1.20") mine else "" }; test(u, u.check()!!) } } finally { s.stop(0) }
    }

    @Test fun `dasar yang sama cukup mengunduh pemasang kecil`() {
        withSmall("abc") { u, r -> assertEquals(40_000, u.size(r)); val f = u.fetch(r, 1) {}; assertEquals(Updater.SMALL, f.name); assertEquals(40_000, f.length()); u.clean(); assertEquals(0, dir.list()!!.size) }
        for (other in listOf("", "abd")) withSmall(other) { u, r -> assertEquals(setup.size.toLong(), u.size(r)); assertEquals(Updater.SETUP, u.fetch(r, 1) {}.name) }
    }

    @Test fun `pemasang kecil yang tidak ada diganti yang penuh`() = withSmall("abc", there = false) { u, r ->
        val f = u.fetch(r, 1) {}; assertEquals(Updater.SETUP, f.name); assertContentEquals(setup, f.readBytes()); assertEquals(setup.size.toLong(), u.size(r))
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
