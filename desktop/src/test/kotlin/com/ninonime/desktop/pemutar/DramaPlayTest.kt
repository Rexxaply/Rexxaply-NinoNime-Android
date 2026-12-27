package com.ninonime.desktop.pemutar

import android.content.Context
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.Supa
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.VideoSubtitle
import com.ninonime.app.data.source.VideoVariant
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.layar.Sample
import com.ninonime.desktop.player.Phase
import com.ninonime.desktop.player.Pick
import com.ninonime.desktop.player.Player
import com.ninonime.desktop.player.ServerGroups
import com.ninonime.desktop.player.Servers
import com.ninonime.desktop.player.StreamSource
import com.ninonime.desktop.player.mpv.Media
import com.ninonime.desktop.player.mpv.MediaHeaders
import com.ninonime.desktop.player.mpv.MpvEngine
import com.ninonime.desktop.player.mpv.MpvEvent
import com.ninonime.desktop.player.mpv.MpvPlace
import org.junit.Assume.assumeTrue
import java.io.File
import java.nio.file.Files
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Drama & Film di pemutar PC: urutan server, server web cadangan, label resolusi, header, dan subtitle VTT. */
class DramaPlayTest {
    private val drama = ContentCategory.DRAMA
    private fun direct(name: String, quality: String = "Otomatis") = VideoStream(name, quality, "https://a/${name.hashCode()}.m3u8")
    private fun web(name: String) = VideoStream(name, "Otomatis", "https://a/e/${name.hashCode()}", isEmbed = true)
    private fun mpv() = File(System.getenv("NINO_MPV").orEmpty()).also { assumeTrue("butuh NINO_MPV", it.isFile) }

    @Test fun `server drama tampil dan digilir menurut prioritas`() {
        val list = listOf(direct("NinoNime 2"), direct("NinoNime VIP"), direct("NinoNime Play · KeepFast"), direct("NinoNime 1"))      // server susulan datang di ujung
        assertEquals(listOf("NinoNime 1", "NinoNime Play · KeepFast", "NinoNime VIP", "NinoNime 2"), ServerGroups.of(list, emptySet(), Servers.order(list, drama)).map { it.name })
        assertEquals(3, Servers.next(list, 0, setOf(0), drama)); assertEquals(2, Servers.next(list, 3, setOf(0, 3), drama)); assertNull(Servers.next(list, 1, setOf(0, 1, 2, 3), drama))
        assertEquals(listOf(0, 1, 2, 3), Servers.order(list, ContentCategory.ANIME)); assertEquals(1, Servers.next(list, 0, setOf(0), ContentCategory.ANIME))
    }

    @Test fun `server web Tap2Play tidak dihitung selama ada server langsung`() {
        val spare = List(3) { web("NinoNime Play (Web) · $it") }
        assertEquals(3, Servers.hidden(spare, drama)); assertEquals(0, Servers.hidden(spare + direct("NinoNime 1"), drama))
        assertEquals(1, Servers.hidden(spare + web("NinoNime 2 Web") + direct("NinoNime 1"), drama))      // server web sumber lain tetap disebut
        assertEquals(1, Servers.hidden(listOf(web("WEB"), direct("PixelDrain")), ContentCategory.ANIME))
    }

    @Test fun `label resolusi mengikuti videonya`() {
        val list = listOf(direct("NinoNime Play · Vip"), direct("NinoNime 2", ""), direct("Lebar", "800p"), VideoStream("NinoNime 1", "1080p", "https://a/1", variants = listOf(VideoVariant("1080p", 1080, "https://a/1"), VideoVariant("800p", 800, "https://a/2"))))
        fun labels(seen: Map<Pick, Int>) = ServerGroups.of(list, emptySet(), seen = seen).map { it.summary }
        assertEquals(listOf("Otomatis", "", "800p", "1080p, 800p"), labels(emptyMap()))
        assertEquals(listOf("Otomatis (1080p)", "720p", "1080p", "1080p, 800p"), labels(mapOf(Pick(0, -1) to 1080, Pick(1, -1) to 720, Pick(2, -1) to 1080, Pick(3, 1) to 1080)))
    }

    @Test fun `header pemutar asal diteruskan utuh`() {
        val m = Servers.media(direct("NinoNime Play · Vip").copy(headers = VideoServer.FILM, isHls = true, subtitles = listOf(VideoSubtitle("Indonesia", "https://a/s?id=1", "id"))), -1, "x", 0)
        val h = MediaHeaders(m.url, m.headers)
        assertEquals(listOf("UA Film", "https://pemutar.contoh/e/1"), listOf(h.agent, h.referer)); assertEquals(listOf("Origin: https://pemutar.contoh"), h.fields); assertTrue(m.hls)
    }

    /** CDN drama menolak daftar putar maupun potongan videonya bila salah satu header hilang. */
    @Test fun `mpv memutar HLS berheader dengan subtitle VTT`() {
        val bin = mpv(); val events = LinkedBlockingQueue<MpvEvent>()
        VideoServer().use { s ->
            MpvEngine(bin, MpvPlace.Inside(0), Files.createTempDirectory("nn").toFile(), null, 80, listOf("--vo=null", "--ao=null")) { if (it == MpvEvent.Opened || it == MpvEvent.Picture || it is MpvEvent.Failed) events += it }.use { e ->
                val v = VideoStream("NinoNime Play · Vip", "Otomatis", "${s.base}/film.m3u8", VideoServer.FILM, isHls = true, subtitles = listOf(VideoSubtitle("Indonesia", "${s.base}/sub.vtt", "id", true)))
                e.load(Servers.media(v, -1, "Film", 0), 1f, false)
                assertEquals(listOf<MpvEvent?>(MpvEvent.Opened, MpvEvent.Picture), List(2) { events.poll(30, TimeUnit.SECONDS) })
                waitFor("subtitle tampil", 5) { runCatching { e.run("get_property", "sub-text").toString() }.getOrNull().orEmpty().contains("contoh subtitle") }
                for (path in listOf("/film.m3u8", "/film.ts", "/sub.vtt")) { val got = s.seen.first { it.first == path }.second; for ((k, x) in VideoServer.FILM) assertEquals(x, got[k.lowercase()], "$k di $path") }
                e.load(Media(v.url, VideoServer.FILM - "Origin", "Tanpa Origin", hls = true), 1f, false); assertTrue(events.poll(30, TimeUnit.SECONDS) is MpvEvent.Failed)
            }
        }
    }

    /** Server web muncul lebih dulu, server langsungnya menyusul; resolusinya baru diketahui setelah diputar. */
    @Test fun `film diputar dari server susulan dan resolusinya terbaca`() {
        mpv(); val d = Files.createTempDirectory("nn").toFile(); Boot.context = Context(d, d); Supa.init(Boot.context)
        val a = Sample.anime(0, 900_001).copy(type = "Movie", category = drama)
        VideoServer().use { s ->
            Player.extraArgs = listOf("--vo=null", "--ao=null", "--http-proxy=")
            Player.source = object : StreamSource {
                override suspend fun streams(a: Anime, n: Int, info: EpInfo?) = List(3) { web("NinoNime Play (Web) · $it") }
                override suspend fun more(a: Anime, n: Int, info: EpInfo?) = listOf(VideoStream("NinoNime 2", "Otomatis", "${s.base}/film.m3u8", VideoServer.FILM, isHls = true), VideoStream("NinoNime 1", "1080p", "${s.base}/tolak.mp4"))
            }
            try {
                SwingUtilities.invokeAndWait { Player.watch(a, 1); Player.attach(0) }
                waitFor("gambar pertama") { Player.phase is Phase.Playing }
                assertEquals(setOf(1), Player.failed); assertEquals(0, Player.server); assertEquals(0, Player.hidden)      // NinoNime 1 dicoba dulu walau datang belakangan
                waitFor("resolusinya terbaca", 5) { Player.quality?.label == "Otomatis (1080p)" }
                assertEquals(listOf("NinoNime 1", "NinoNime 2"), Player.groups.map { it.name })
            } finally { SwingUtilities.invokeAndWait { Player.close() }; Player.extraArgs = emptyList() }
        }
    }
}
