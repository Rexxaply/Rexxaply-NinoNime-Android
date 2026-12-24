package com.ninonime.desktop.pemutar

import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.layar.InfoSample
import androidx.compose.runtime.remember
import android.content.Context
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import com.ninonime.app.data.Anime
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.Supa
import com.ninonime.app.data.source.VideoStream
import com.ninonime.desktop.images.ImageStore
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.layar.Sample
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.layout.Metrics
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.handleKey
import com.ninonime.desktop.platform.WindowControl
import com.ninonime.desktop.platform.WindowFocus
import com.ninonime.desktop.player.Phase
import com.ninonime.desktop.player.Player
import com.ninonime.desktop.player.StreamSource
import com.ninonime.desktop.theme.NinoTheme
import com.ninonime.desktop.ui.player.PlayerScreen
import java.awt.Toolkit
import org.junit.Assume.assumeTrue
import java.awt.Rectangle
import java.awt.Robot
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.Base64
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertTrue

/** mpv di dalam jendela aplikasi sungguhan, digerakkan dengan tetikus dan papan ketik sungguhan. Hanya di Windows (CI menjalankannya terpisah). */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
class WindowTest {
    private val robot by lazy { Robot() }
    private fun ui(block: () -> Unit) = SwingUtilities.invokeAndWait(block)

    @Test fun `video tampil dan bisa dikendalikan`() {
        assumeTrue("hanya di Windows dengan layar", System.getenv("NINO_LAYAR") == "1")
        val d = Files.createTempDirectory("nn").toFile(); Boot.context = Context(d, d); Supa.init(Boot.context); ImageStore.fetch = Sample.images
        VideoServer().use { s ->
            val log = File(d, "mpv.log")
            Player.extraArgs = listOf("--ao=null", "--http-proxy=", "--log-file=${log.path}", "--msg-level=input=trace")
            Player.source = object : StreamSource {
                override suspend fun streams(a: Anime, n: Int, info: EpInfo?) = listOf(VideoStream("PixelDrain", "720p", "${s.base}/contoh.mp4", subtitles = listOf(com.ninonime.app.data.source.VideoSubtitle("Indonesia", "${s.base}/sub.srt", "id"))), VideoStream("Kedua", "480p", "${s.base}/contoh.mp4"))
            }
            lateinit var w: ComposeWindow
            val nav = Navigator()
            ui {
                w = ComposeWindow().apply {
                    setBounds(20, 10, 980, 640); title = "Uji pemutar"
                    setContent(onPreviewKeyEvent = nav::handleKey) { NinoTheme { BoxWithConstraints(Modifier.fillMaxSize()) { CompositionLocalProvider(LocalMetrics provides Metrics.of(maxWidth.value, maxHeight.value)) { if (!Player.floating) PlayerScreen() } } } }
                    isVisible = true; toFront()
                }
                Player.watch(Sample.anime(0, 900_000).copy(type = "TV", eps = 12), 3)
            }
            try {
                waitFor("gambar pertama", 60) { Player.phase is Phase.Playing && Player.posMs > 800 }
                val at = w.contentPane.locationOnScreen; val k = w.graphicsConfiguration.defaultTransform.scaleX
                println("jendela di $at skala $k, panel ${Player.panel}")
                robot.mouseMove(at.x + 300, at.y + 200); Thread.sleep(200); robot.mouseMove(at.x + 320, at.y + 260); Thread.sleep(900); shoot("putar-1", w)
                assertTrue(moving(at.x + 200, at.y + 220), "gambarnya tidak bergerak atau tidak terlihat")
                val videoW = (w.contentPane.width - (w.contentPane.width * .25f).coerceIn(300f, 460f)).toInt()
                val before = Player.panel
                // tombol panel di pojok kanan atas video (lihat header() di resources/mpv/pemutar/kontrol.lua: 46,48 satuan desain, skala minimal .74)
                click(at.x + videoW - 34, at.y + 35); waitFor("panel ditutup lewat tombol di video", 5) { Player.panel != before }
                Thread.sleep(900); shoot("putar-2", w)
                robot.mouseMove(at.x + 300, at.y + 300); press(KeyEvent.VK_F); waitFor("tombol F sesudah mengeklik video", 5) { WindowControl.full }
                press(KeyEvent.VK_F); waitFor("F lagi", 5) { !WindowControl.full }
                val pos = Player.posMs; press(KeyEvent.VK_L); waitFor("maju lewat papan ketik", 5) { Player.posMs > pos + 8_000 }
                // jendela melayang: mpv pindah ke jendelanya sendiri lalu kembali, dari posisi yang sama
                val away = Player.posMs; press(KeyEvent.VK_W); waitFor("jendela melayang tampil", 30) { Player.floating && Player.phase is Phase.Playing && Player.posMs > away - 3_000 }
                val screen = Toolkit.getDefaultToolkit().screenSize; Thread.sleep(1_200); shoot("melayang", Rectangle(screen))
                assertTrue(moving(screen.width - 160, screen.height - 190), "video melayangnya tidak terlihat di sudut kanan bawah")
                ui { Player.toggleFloat() }; waitFor("kembali ke dalam aplikasi", 30) { !Player.floating && Player.phase is Phase.Playing }
                ui { WindowFocus.claim(w) }; robot.mouseMove(at.x + 300, at.y + 300); Thread.sleep(600); shoot("putar-3", w)
                press(KeyEvent.VK_ESCAPE); waitFor("Esc menutup pemutar", 5) { !Player.open }
                Thread.sleep(1_500); press(KeyEvent.VK_F1); waitFor("papan ketik kembali ke aplikasi", 5) { nav.help }
                waitFor("mpv tertutup", 10) { ProcessHandle.allProcesses().noneMatch { p -> p.info().command().orElse("").let { it == System.getenv("NINO_MPV") } } }
            } catch (e: Throwable) {
                shoot("putar-gagal", w); println("video di ${Player.posMs} ms, panel ${Player.panel}, penuh ${WindowControl.full}, fokus ${w.isFocused} ${w.focusOwner}")
                log.readLines().filter { "key" in it && "[input]" in it && "add:" !in it || "win32" in it || "[pemutar" in it }.takeLast(140).forEach { println("mpv " + it.take(200)) }
                throw e
            } finally { ui { Player.close(); w.dispose() }; Player.extraArgs = emptyList() }
        }
    }

    /** Roda tetikus sungguhan di jendela sungguhan: halaman info bergulir di mana pun kursornya, juga setelah berpindah-pindah dengan cepat. */
    @Test fun `roda tetikus menggulir halaman info`() {
        assumeTrue("hanya di Windows dengan layar", System.getenv("NINO_LAYAR") == "1")
        val d = Files.createTempDirectory("nn").toFile(); Boot.context = Context(d, d); Supa.init(Boot.context); ImageStore.fetch = Sample.images
        lateinit var w: ComposeWindow
        ui {
            w = ComposeWindow().apply {
                setBounds(0, 0, 1010, 720); title = "Uji gulir"
                setContent { NinoTheme { BoxWithConstraints(Modifier.fillMaxSize()) { CompositionLocalProvider(LocalMetrics provides Metrics.of(maxWidth.value, maxHeight.value), LocalNavigator provides remember { Navigator() }) { InfoSample() } } } }
                isVisible = true; toFront()
            }
        }
        try {
            Thread.sleep(3_500); val at = w.contentPane.locationOnScreen; val size = w.contentPane.size
            fun view() = robot.createScreenCapture(Rectangle(at.x + 100, at.y + 80, size.width - 140, size.height - 100)).let { it.getRGB(0, 0, it.width, it.height, null, 0, it.width) }
            fun wheel(x: Double, y: Double, n: Int) { robot.mouseMove(at.x + (size.width * x).toInt(), at.y + (size.height * y).toInt()); Thread.sleep(120); robot.mouseWheel(n) }
            // cepat bergantian dulu: dulu penggulir yang satu mematikan yang lain
            for (i in 1..6) { wheel(.18, .85, 1); wheel(.7, .85, 1) }
            Thread.sleep(900); shoot("gulir-1", w)
            for ((name, x, y, n) in listOf(Spot("kanan", .7, .85, -2), Spot("kepala", .7, .2, -2), Spot("kotak info", .18, .85, 2), Spot("kanan lagi", .7, .6, 2), Spot("sela", .3, .5, -1))) {
                val before = view(); wheel(x, y, n); Thread.sleep(900); assertTrue(!before.contentEquals(view()), "roda di $name tidak merespons")
            }
            shoot("gulir-2", w)
        } finally { ui { w.dispose() } }
    }
    private data class Spot(val name: String, val x: Double, val y: Double, val n: Int)

    private fun click(x: Int, y: Int) { robot.mouseMove(x - 40, y + 60); Thread.sleep(250); robot.mouseMove(x, y); Thread.sleep(350); robot.mousePress(InputEvent.BUTTON1_DOWN_MASK); Thread.sleep(70); robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); Thread.sleep(400) }
    private fun press(code: Int) { robot.keyPress(code); Thread.sleep(50); robot.keyRelease(code); Thread.sleep(200) }

    /** Gradasi di video uji berputar pelan: titik yang sama harus berubah warna, dan tidak hitam. */
    private fun moving(x: Int, y: Int): Boolean { val a = robot.getPixelColor(x, y); for (i in 1..40) { Thread.sleep(500); val b = robot.getPixelColor(x, y); if (b.red + b.green + b.blue > 60 && a != b) return true }; return false }

    private fun shoot(name: String, w: ComposeWindow) = shoot(name, Rectangle(w.locationOnScreen, w.size))
    private fun shoot(name: String, area: Rectangle) {
        val img = robot.createScreenCapture(area)
        val rgb = BufferedImage(img.width, img.height, BufferedImage.TYPE_INT_RGB).apply { graphics.drawImage(img, 0, 0, null) }
        val out = ByteArrayOutputStream(); ImageIO.write(rgb, "jpg", out)
        Base64.getEncoder().encodeToString(out.toByteArray()).chunked(4000).forEach { println("LAYAR|$name|$it") }
    }
}
