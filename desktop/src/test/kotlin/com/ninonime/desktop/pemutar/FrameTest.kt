package com.ninonime.desktop.pemutar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import com.ninonime.desktop.platform.FullFrame
import com.ninonime.desktop.platform.NormalSize
import com.ninonime.desktop.platform.TitleBar
import com.ninonime.desktop.platform.WindowChrome
import com.ninonime.desktop.platform.isWindows
import com.ninonime.desktop.shell.LocalFrame
import com.ninonime.desktop.shell.WindowButtons
import com.ninonime.desktop.shell.WindowFrame
import com.ninonime.desktop.shell.titleDrag
import com.ninonime.desktop.theme.NinoTheme
import com.ninonime.desktop.theme.Nn
import java.awt.Point
import java.awt.Rectangle
import java.awt.Robot
import java.awt.Toolkit
import java.awt.event.InputEvent
import java.io.ByteArrayOutputStream
import java.util.Base64
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue

/** Jendela tanpa bilah judul di Windows sungguhan: isinya sampai ke tepi atas, dan masih bisa digeser, dimaksimalkan, serta ditutup. */
class FrameTest {
    @Test fun `bilah judul hilang dan jendelanya tetap bisa dipakai`() {
        assumeTrue("butuh Windows dengan layar", isWindows && System.getenv("NINO_LAYAR") == "1")
        val robot = Robot(); lateinit var w: ComposeWindow; lateinit var frame: WindowFrame; var closed = false
        fun ui(f: () -> Unit) = SwingUtilities.invokeAndWait(f)
        ui {
            w = ComposeWindow().apply { setBounds(120, 90, 720, 460); title = "Uji bingkai"; isVisible = true; toFront() }
            WindowChrome.dark(w); assertTrue(TitleBar.hide(w), "bilah judul tidak bisa dihilangkan")
            frame = WindowFrame(w) { closed = true }
            w.setContent { NinoTheme { CompositionLocalProvider(LocalFrame provides frame) { Box(Modifier.fillMaxSize().background(Nn.Red).titleDrag(48f)) { WindowButtons(Modifier.align(Alignment.TopEnd).padding(7.dp)) } } } }
        }
        try {
            Thread.sleep(2_000); shoot(robot, "bingkai-1")
            val at = w.contentPane.locationOnScreen
            println("jendela ${w.bounds}, isi $at ${w.contentPane.size}, sela ${w.insets}")
            assertTrue(at.y - w.y <= 2, "masih ada sela di atas: ${at.y - w.y}")
            assertTrue(w.contentPane.height >= w.height - 12, "isinya tidak memenuhi jendela")
            // merah sampai ke tepi atas = tidak ada bilah judul
            val c = robot.getPixelColor(at.x + 200, at.y + 3); assertTrue(c.red > 180 && c.green < 80, "tepi atas berwarna $c")
            // digeser dari bagian atasnya
            val from = w.location; robot.mouseMove(at.x + 200, at.y + 20); Thread.sleep(300); robot.mousePress(InputEvent.BUTTON1_DOWN_MASK); Thread.sleep(150)
            for (i in 1..12) { robot.mouseMove(at.x + 200 + i * 10, at.y + 20 + i * 5); Thread.sleep(40) }
            robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); Thread.sleep(700); println("digeser dari $from ke ${w.location}")
            assertTrue(w.x - from.x in 90..130 && w.y - from.y in 40..70, "tidak ikut digeser: $from ke ${w.location}")
            // sesudah digeser, tombolnya masih menerima klik
            val b = w.contentPane.locationOnScreen; robot.mouseMove(b.x + w.contentPane.width - 28, b.y + 24); Thread.sleep(400); shoot(robot, "bingkai-2")
            robot.mousePress(InputEvent.BUTTON1_DOWN_MASK); Thread.sleep(80); robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); waitFor("tombol tutup", 5) { closed }
            val normal = NormalSize(w); val small = w.size
            ui { w.placement = WindowPlacement.Maximized }; Thread.sleep(1_500); shoot(robot, "bingkai-3")
            val top = w.contentPane.locationOnScreen.y; println("dimaksimalkan: isi mulai di $top, sela ${w.insets}"); assertEquals(0, top)
            // layar penuh dari jendela yang dimaksimalkan: merah sampai ke keempat tepinya, tanpa sela dan tanpa sudut bulat
            val full = FullFrame(w); val screen = Toolkit.getDefaultToolkit().screenSize
            fun filled(name: String) {
                ui { assertTrue(full.set(true)) }; Thread.sleep(1_500); shoot(robot, name)
                println("$name: ${w.bounds}, isi ${w.contentPane.locationOnScreen} ${w.contentPane.size}, sela ${w.insets}"); assertEquals(screen, w.contentPane.size); assertEquals(Point(0, 0), w.contentPane.locationOnScreen)
                for ((x, y) in listOf(0 to 0, 0 to screen.height / 2, screen.width / 2 to 0, screen.width - 1 to screen.height / 2, screen.width / 2 to screen.height - 1, 0 to screen.height - 1, screen.width - 1 to screen.height - 1)) robot.getPixelColor(x, y).let { p -> assertTrue(p.red > 180 && p.green < 80, "$name: titik $x,$y berwarna $p") }
            }
            filled("bingkai-4")
            // kembali ke maksimal, seperti keluar dari menonton layar penuh: tepi atasnya tidak boleh terpotong, dan taskbar terlihat lagi
            ui { assertTrue(full.set(false)) }; Thread.sleep(1_500); shoot(robot, "bingkai-6"); assertEquals(WindowPlacement.Maximized, w.placement)
            println("kembali: ${w.bounds}, isi ${w.contentPane.locationOnScreen} ${w.contentPane.size}, keadaan ${w.extendedState}")
            assertEquals(0, w.contentPane.locationOnScreen.y); assertTrue(w.contentPane.height < Toolkit.getDefaultToolkit().screenSize.height, "menutupi taskbar")
            // sepulang dari layar penuh, tombol ukurannya langsung bekerja di klik pertama
            assertTrue(frame.maximized); ui { frame.toggle() }; Thread.sleep(1_500); assertEquals(WindowPlacement.Floating, w.placement); assertFalse(frame.maximized); ui { normal.restore() }; Thread.sleep(800); println("biasa: ${w.bounds}"); assertEquals(small, w.size); assertTrue(w.contentPane.locationOnScreen.y - w.y <= 2, "bilah judul kembali sesudah layar penuh"); shoot(robot, "bingkai-5")
            // dari jendela biasa: kembali ke letak dan ukuran yang sama persis
            val place = w.bounds; filled("bingkai-7"); ui { assertTrue(full.set(false)) }; Thread.sleep(1_200); assertEquals(place, w.bounds); assertEquals(WindowPlacement.Floating, w.placement)
            ui { frame.toggle() }; Thread.sleep(1_200); assertEquals(WindowPlacement.Maximized, w.placement); ui { frame.toggle() }; Thread.sleep(1_200); assertEquals(place, w.bounds)
            ui { frame.minimize() }; Thread.sleep(1_200); assertTrue(w.isMinimized, "tidak mengecil di klik pertama"); ui { w.isMinimized = false }; Thread.sleep(1_200); assertEquals(place, w.bounds)
        } catch (e: Throwable) { shoot(robot, "bingkai-gagal"); println("jendela ${w.bounds}, sela ${w.insets}"); throw e } finally { ui { w.dispose() } }
    }

    private fun shoot(robot: Robot, name: String) {
        val out = ByteArrayOutputStream(); ImageIO.write(robot.createScreenCapture(Rectangle(Toolkit.getDefaultToolkit().screenSize)), "jpg", out)
        Base64.getEncoder().encodeToString(out.toByteArray()).chunked(4000).forEach { println("LAYAR|$name|$it") }
    }
}
