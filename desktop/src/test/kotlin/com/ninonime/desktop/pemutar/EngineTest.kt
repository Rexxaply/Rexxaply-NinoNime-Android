package com.ninonime.desktop.pemutar

import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.SkipAction
import com.ninonime.app.data.SkipLabel
import com.ninonime.app.data.SkipType
import com.ninonime.desktop.player.PlayerNotes
import com.ninonime.desktop.player.SkipButton
import com.ninonime.desktop.player.mpv.Media
import com.ninonime.desktop.player.mpv.MediaHeaders
import com.ninonime.desktop.player.mpv.MediaSub
import com.ninonime.desktop.player.mpv.MpvEngine
import com.ninonime.desktop.player.mpv.MpvEvent
import com.ninonime.desktop.player.mpv.MpvPlace
import com.ninonime.desktop.player.mpv.subFormat
import com.ninonime.desktop.player.mpv.watchedToEnd
import com.ninonime.desktop.player.mpv.webUrl
import com.ninonime.desktop.player.net.DnsProxy
import org.junit.Assume.assumeTrue
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.InetAddress
import java.net.Socket
import java.nio.file.Files
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EngineTest {
    private fun SkipButton.label(pos: Long, dur: Long, hasNext: Boolean) = button(pos, dur, hasNext)?.text.orEmpty()

    /** Kontrol tersembunyi: S untuk tombol yang letaknya pasti langsung jalan; untuk cadangan memunculkan kontrolnya dulu, tekanan kedua baru melewati. */
    @Test fun `tombol S mengikuti tombol lewati yang terlihat`() {
        val bin = System.getenv("NINO_MPV").orEmpty(); assumeTrue("butuh NINO_MPV", File(bin).isFile)
        val asked = LinkedBlockingQueue<String>(); val cursor = AtomicReference("tampil")
        VideoServer().use { s -> MpvEngine(File(bin), MpvPlace.Inside(0), Files.createTempDirectory("nn").toFile(), null, 80, listOf("--vo=null", "--ao=null")) { e ->
            val m = (e as? MpvEvent.Message)?.args.orEmpty(); if (m.getOrNull(1) == "kursor") cursor.set(m[2]) else m.getOrNull(1)?.let(asked::add)
        }.use { e ->
            fun show(b: SkipLabel?) { e.set("user-data/ninonime/lewati", PlayerNotes.skip(b)); Thread.sleep(300) }
            fun press() = run { e.run("keypress", "s"); asked.poll(700, TimeUnit.MILLISECONDS) }
            e.load(Media("${s.base}/contoh.mp4", emptyMap(), "Uji"), 1f, false); waitFor("kontrolnya tersembunyi") { cursor.get() == "hilang" }
            show(SkipLabel("Lewati Intro (70s)", withControls = false)); assertEquals("lewati", press()); assertEquals("hilang", cursor.get())
            show(SkipLabel("Lewati Intro (+90s)", withControls = true)); assertEquals(null, press()); assertEquals("tampil", cursor.get())
            assertEquals("lewati", press())
        } }
    }

    @Test fun `mpv sungguhan memutar, meneruskan header, dan melaporkan kegagalan`() {
        val bin = System.getenv("NINO_MPV").orEmpty(); assumeTrue("butuh NINO_MPV", File(bin).isFile)
        val events = LinkedBlockingQueue<MpvEvent>()
        fun next() = events.poll(30, TimeUnit.SECONDS)
        VideoServer().use { s -> DnsProxy(allowLocal = true) { InetAddress.getAllByName("127.0.0.1").toList() }.use { proxy ->
            val host = s.base.replace("127.0.0.1", "video.uji")      // hanya dikenal oleh proxy
            MpvEngine(File(bin), MpvPlace.Inside(0), Files.createTempDirectory("nn").toFile(), proxy.address, 80, listOf("--vo=null", "--ao=null")) { if (it !is MpvEvent.Prop && (it as? MpvEvent.Message)?.args?.getOrNull(1) != "kursor") events += it }.use { e ->
                e.load(Media("$host/contoh.mp4", mapOf("User-Agent" to "UA Uji", "Referer" to "https://situs/", "X-Uji" to "ya", "Host" to "salah"), "Judul · Episode 1", subs = listOf(MediaSub("$host/sub.srt", "Indonesia", "id", true)), startMs = 120_000), 1.25f, false)
                assertEquals(MpvEvent.Opened, next()); assertEquals(MpvEvent.Picture, next())
                val h = s.seen.first { it.first == "/contoh.mp4" }.second
                assertEquals(listOf("UA Uji", "https://situs/", "ya"), listOf(h["user-agent"], h["referer"], h["x-uji"])); assertTrue(h["host"]!!.startsWith("video.uji"))
                assertTrue(e.run("get_property", "time-pos").toString().toDouble() in 119.0..125.0); assertEquals("1.250000", e.run("get_property", "speed").toString()); assertEquals("1", e.run("get_property", "sid").toString())
                e.run("keypress", "s"); assertEquals(MpvEvent.Message(listOf("ninonime-app", "lewati")), next())
                e.run("keypress", "ESC"); assertEquals(MpvEvent.Message(listOf("ninonime-app", "keluar")), next())
                e.set("user-data/ninonime/episode", mapOf("now" to 1, "items" to listOf(mapOf("code" to 1, "label" to "1"), mapOf("code" to 2, "label" to "2"))))
                Thread.sleep(300); e.run("keypress", "n"); assertEquals(MpvEvent.Message(listOf("ninonime-episode", "2")), next())
                e.load(Media("$host/tolak.mp4", emptyMap(), "Ditolak"), 1f, false); assertEquals(MpvEvent.Failed(403), next())
                e.load(Media("$host/contoh.mp4", emptyMap(), "Akhir", startMs = 398_500), 1f, true); assertEquals(listOf(MpvEvent.Opened, MpvEvent.Picture, MpvEvent.Ended), List(3) { next() })
                // subtitle yang ditolak server (403) di dekat akhir: videonya tetap dianggap selesai, bukan gagal
                e.load(Media("$host/contoh.mp4", emptyMap(), "Subtitle hilang", subs = listOf(MediaSub("$host/hilang.srt", "Indonesia", "id", true)), startMs = 398_500), 1f, false)
                assertEquals(listOf(MpvEvent.Opened, MpvEvent.Picture, MpvEvent.Ended), List(3) { next() }); assertTrue(s.seen.any { it.first == "/hilang.srt" })
                e.load(Media("$host/contoh.mp4", emptyMap(), "Akhir", startMs = 398_500), 1f, true); assertEquals(listOf(MpvEvent.Opened, MpvEvent.Picture, MpvEvent.Ended), List(3) { next() })
                assertEquals(null, s.seen.last().second["x-uji"], "header judul lama terbawa")
            }
        } }
    }

    /** Donghua tidak pernah ditanyakan ke AniSkip, jadi yang dipakai bab bawaan videonya. */
    @Test fun `lewati intro memakai bab video dan mendarat di akhir babnya`() {
        val bin = System.getenv("NINO_MPV").orEmpty(); assumeTrue("butuh NINO_MPV", File(bin).isFile)
        val events = LinkedBlockingQueue<MpvEvent>(); val dir = Files.createTempDirectory("nn").toFile()
        val bab = File(dir, "bab.txt").apply { writeText(";FFMETADATA1\n" + listOf(Triple(0, 90, "Prolog"), Triple(90, 160, "OP"), Triple(160, 300, "Episode"), Triple(300, 390, "Ending")).joinToString("") { (a, b, t) -> "[CHAPTER]\nTIMEBASE=1/1\nSTART=$a\nEND=$b\ntitle=$t\n" }) }
        VideoServer().use { s -> MpvEngine(File(bin), MpvPlace.Inside(0), dir, null, 80, listOf("--vo=null", "--ao=null", "--chapters-file=${bab.path}")) { if (it !is MpvEvent.Prop && it !is MpvEvent.Message) events.add(it) }.use { e ->
            e.load(Media("${s.base}/contoh.mp4", emptyMap(), "Bab", startMs = 110_000), 1f, true); assertEquals(MpvEvent.Opened, events.poll(30, TimeUnit.SECONDS)); assertEquals(MpvEvent.Picture, events.poll(30, TimeUnit.SECONDS))
            e.set("pause", true)
            fun sec(name: String) = e.run("get_property", name).toString().toDouble()
            val b = SkipButton(Anime(id = 5, title = "Uji", category = ContentCategory.DONGHUA), 1, "1")
            runBlocking { b.load((sec("duration") * 1000).toLong()) { e.run("get_property", "chapter-list") } }
            assertEquals(listOf(90_000L to 160_000L, SkipType.INTRO), b.segments.first().let { listOf(it.startMs to it.endMs, it.type) }); assertEquals(SkipType.ENDING, b.segments.last().type)
            val dur = (sec("duration") * 1000).toLong()
            assertEquals("Lewati Intro (50s)", b.label(110_000, dur, true)); assertEquals("", b.label(20_000, dur, true))      // jenisnya sudah pasti: tanpa cadangan
            e.run("seek", (b.click(110_000, dur, true) as SkipAction.Seek).ms / 1000.0, "absolute+exact"); waitFor("mendarat di 2:40") { sec("time-pos") in 159.9..160.1 }
            val at = sec("time-pos"); assertEquals("", b.label((at * 1000).toLong(), dur, true))
            val end = b.segments.last().endMs; assertEquals(dur, end)      // bab terakhir berakhir di ujung video
            assertTrue(b.label(310_000, dur, true).startsWith("Lewati Ending (")); assertEquals(SkipAction.Next, b.click(310_000, dur, true))
            assertEquals(SkipAction.Seek(end), SkipButton(Anime(id = 5, title = "Uji", category = ContentCategory.DONGHUA), 1, "1").also { runBlocking { it.load(dur) { e.run("get_property", "chapter-list") } } }.click(310_000, dur, false))

            // Film & Drama: babnya sama, tapi tidak dibaca dan tombolnya tidak pernah ada; begitu pula video titipan HP yang tidak dikenal
            for ((a, known) in listOf(Anime(id = 5, title = "Film", category = ContentCategory.DRAMA) to true, Anime(id = 0, title = "Titipan") to false)) {
                val d = SkipButton(a, 1, "1", known); runBlocking { d.load(dur) { error("babnya tidak boleh dibaca") } }
                assertTrue(d.segments.isEmpty()); for (ms in 0L..dur step 5_000) { assertEquals("", d.label(ms, dur, true)); assertEquals(null, d.click(ms, dur, true)) }
            }
            // Donghua tanpa bab: tombol cadangan, dan tetap diingat setelah server berganti
            val g = SkipButton(Anime(id = 5, title = "Uji", category = ContentCategory.DONGHUA), 1, "1"); runBlocking { g.load(dur) { null } }
            assertTrue(g.button(5_000, dur, true)!!.withControls); assertFalse(b.button(120_000, dur, true)!!.withControls)      // hanya cadangan yang ikut hilang bersama kontrolnya
            assertEquals("Lewati Intro (+90s)", g.label(5_000, dur, true)); assertEquals("Lewati Ending", g.label(dur - 60_000, dur, true)); assertEquals("", g.label(dur - 60_000, dur, false))
            assertEquals(SkipAction.Seek(95_000), g.click(5_000, dur, true)); runBlocking { g.load(dur) { null } }; assertEquals("", g.label(5_000, dur, true))
        } }
    }

    @Test fun `playlist dari internet tidak bisa membuka berkas di PC, video unduhan tetap bisa`() {
        val bin = System.getenv("NINO_MPV").orEmpty(); assumeTrue("butuh NINO_MPV", File(bin).isFile)
        val events = LinkedBlockingQueue<MpvEvent>(); val dir = Files.createTempDirectory("nn").toFile()
        val film = File(dir, "film.ts").apply { writeBytes(EngineTest::class.java.getResourceAsStream("/uji/film.ts")!!.readBytes()) }
        val sub = File(dir, "film.srt").apply { writeText("1\n00:00:00,100 --> 00:00:03,000\nIni contoh subtitle.\n") }
        VideoServer().use { s -> MpvEngine(File(bin), MpvPlace.Inside(0), dir, null, 80, listOf("--vo=null", "--ao=null")) { if (it !is MpvEvent.Prop && it !is MpvEvent.Message) events += it }.use { e ->
            s.extra["/jahat.m3u8"] = "#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXTINF:4.0,\nfile:${film.path.replace('\\', '/')}\n#EXT-X-ENDLIST\n".toByteArray()
            e.load(Media("${s.base}/jahat.m3u8", emptyMap(), "Jahat", hls = true), 1f, false); assertTrue(events.poll(30, TimeUnit.SECONDS) is MpvEvent.Failed, "berkas di PC terbuka")
            e.load(Media(film.path, emptyMap(), "Unduhan", subs = listOf(MediaSub(sub.path, "Indonesia", "id", true))), 1f, false)
            assertEquals(MpvEvent.Opened, events.poll(30, TimeUnit.SECONDS)); assertEquals(MpvEvent.Picture, events.poll(30, TimeUnit.SECONDS))
            assertEquals("1", e.run("get_property", "sid").toString())
        } }
    }

    @Test fun `video habis hanya bila posisinya di ujung`() {
        val ep = 24 * 60_000L
        assertTrue(watchedToEnd(ep, ep)); assertTrue(watchedToEnd(ep - 60_000, ep)); assertTrue(watchedToEnd(ep + 500, ep))
        assertFalse(watchedToEnd(ep - 90_000, ep)); assertFalse(watchedToEnd(ep / 2, ep)); assertFalse(watchedToEnd(0, ep))
        assertFalse(watchedToEnd(5_000, 0)); assertFalse(watchedToEnd(0, 0)); assertFalse(watchedToEnd(0, 8_000)); assertTrue(watchedToEnd(4_000, 8_000))
    }

    @Test fun `header dipilah dan cookie terikat host`() {
        val h = MediaHeaders("https://cdn.contoh:8443/a.m3u8?t=1", mapOf("user-agent" to "A", "Cookie" to "a=1; rusak; b=2", "Range" to "bytes=0-", "Origin" to "https://o\r\nX: y", "Nama salah" to "z"))
        assertEquals("A", h.agent); assertEquals(listOf("Origin: https://oX: y"), h.fields)
        assertEquals(listOf("a=1; path=/; domain=cdn.contoh", "a=1; path=/; domain=cdn.contoh:8443", "b=2; path=/; domain=cdn.contoh", "b=2; path=/; domain=cdn.contoh:8443"), h.cookies.trim().lines())
        assertTrue(webUrl("https://a.b/c d".replace(" ", "%20"))); for (u in listOf("file:///c:/x", "edl://x", "https://a.b/c d", "http:", "")) assertFalse(webUrl(u), u)
        assertEquals(listOf("srt", "ass", "webvtt"), listOf("https://a/x.SRT?t=1", "https://a/x.ssa", "https://a/x").map(::subFormat))
    }

    @Test fun `proxy menolak jaringan rumah`() {
        for (ip in listOf("127.0.0.1", "192.168.1.1", "10.0.0.5", "169.254.1.1", "::1", "fd00::1")) DnsProxy { listOf(InetAddress.getByName(ip)) }.use { p ->
            Socket("127.0.0.1", p.address.substringAfter(':').toInt()).use { c -> c.getOutputStream().write("CONNECT x.uji:443 HTTP/1.1\r\n\r\n".toByteArray()); assertTrue(c.getInputStream().bufferedReader().readLine().contains("502"), ip) }
        }
    }
}
