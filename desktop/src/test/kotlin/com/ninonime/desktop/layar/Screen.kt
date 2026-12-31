package com.ninonime.desktop.layar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.layout.Metrics
import com.ninonime.desktop.theme.NinoTheme
import com.ninonime.desktop.theme.Nn
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import java.io.File
import java.util.Base64

/** Menggambar satu layar ke berkas PNG di build/layar, dan cuplikan kecilnya ke log CI. */
class Screen(val name: String, private val w: Int, private val h: Int, private val density: Float = 1f, content: @Composable () -> Unit) : AutoCloseable {
    private var time = 0L
    private val scene = ImageComposeScene((w * density).toInt(), (h * density).toInt(), Density(density)) {
        NinoTheme {
            BoxWithConstraints(Modifier.fillMaxSize().background(Nn.Bg)) {
                CompositionLocalProvider(LocalMetrics provides Metrics.of(maxWidth.value, maxHeight.value)) { content() }
            }
        }
    }

    /** Memutar [frames] bingkai berjarak 100 ms (cukup untuk menyelesaikan animasi) sambil memberi waktu gambar dimuat. */
    fun run(frames: Int = 16): Screen {
        val start = System.nanoTime()
        val me = Thread.currentThread()
        val guard = kotlin.concurrent.timer(daemon = true, initialDelay = 25_000, period = 400) {      // halaman yang menyusun diri tanpa henti ketahuan letaknya
            println("$name macet di:\n" + me.stackTrace.take(90).joinToString("\n") { "    $it" })
            if (System.nanoTime() - start > 27_000_000_000) Runtime.getRuntime().halt(3)
        }
        repeat(frames) { scene.render(time).close(); time += 100_000_000; Thread.sleep(30) }
        guard.cancel()
        println("$name: $frames bingkai dalam ${(System.nanoTime() - start) / 1_000_000} ms")
        return this
    }
    fun scroll(dy: Float, x: Float = .7f, y: Float = .8f): Screen { scene.sendPointerEvent(PointerEventType.Scroll, Offset(w * density * x, h * density * y), Offset(0f, dy)); return run(12) }
    fun point(x: Float, y: Float): Screen { scene.sendPointerEvent(PointerEventType.Move, Offset(x * density, y * density)); return run(12) }

    fun pixels(): IntArray = scene.render(time).use { img -> org.jetbrains.skia.Bitmap.makeFromImage(img).use { b -> b.readPixels()!!.let { p -> IntArray(p.size / 4) { p[it * 4].toInt() } } } }

    /** Banyaknya piksel terang (salah satu warnanya di atas 150). */
    fun bright(): Int = scene.render(time).use { img -> org.jetbrains.skia.Bitmap.makeFromImage(img).use { b -> val p = b.readPixels()!!; (0 until p.size / 4).count { i -> (0..2).any { p[i * 4 + it].toInt() and 255 > 150 } } } }

    /** Ditekan, digeser bertahap, lalu dilepas. */
    fun drag(x0: Float, y0: Float, x1: Float, y1: Float): Screen {
        fun at(t: Float) = Offset((x0 + (x1 - x0) * t) * density, (y0 + (y1 - y0) * t) * density)
        var ms = time / 1_000_000
        scene.sendPointerEvent(PointerEventType.Move, at(0f), timeMillis = ms)
        scene.sendPointerEvent(PointerEventType.Press, at(0f), timeMillis = ms, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
        for (i in 1..12) { ms += 16; scene.sendPointerEvent(PointerEventType.Move, at(i / 12f), timeMillis = ms, buttons = PointerButtons(isPrimaryPressed = true)); scene.render(time).close(); time += 16_000_000 }
        scene.sendPointerEvent(PointerEventType.Release, at(1f), timeMillis = ms + 8, buttons = PointerButtons(), button = PointerButton.Primary)
        return run(24)
    }

    fun click(x: Float, y: Float): Screen {
        val at = Offset(x * density, y * density)
        scene.sendPointerEvent(PointerEventType.Move, at); scene.sendPointerEvent(PointerEventType.Press, at); scene.sendPointerEvent(PointerEventType.Release, at)
        return run(12)
    }

    fun rightClick(x: Float, y: Float): Screen {
        val at = Offset(x * density, y * density)
        scene.sendPointerEvent(PointerEventType.Move, at)
        scene.sendPointerEvent(PointerEventType.Press, at, buttons = PointerButtons(isSecondaryPressed = true), button = PointerButton.Secondary)
        scene.sendPointerEvent(PointerEventType.Release, at, buttons = PointerButtons(), button = PointerButton.Secondary)
        return run(12)
    }

    /** Membaca QR dari gambar layarnya sendiri, seperti kamera HP. */
    fun readQr(): String? {
        val img = scene.render(time); val bmp = javax.imageio.ImageIO.read(img.encodeToData(EncodedImageFormat.PNG)!!.bytes.inputStream()); img.close()
        val src = com.google.zxing.RGBLuminanceSource(bmp.width, bmp.height, bmp.getRGB(0, 0, bmp.width, bmp.height, null, 0, bmp.width))
        return runCatching { com.google.zxing.qrcode.QRCodeReader().decode(com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(src)), mapOf(com.google.zxing.DecodeHintType.TRY_HARDER to true)).text }.getOrNull()
    }

    fun shoot(tag: String = ""): Screen {
        val img = scene.render(time)
        val id = if (tag.isEmpty()) name else "$name-$tag"
        System.getProperty("ninonime.layar")?.let { File(it).apply { mkdirs() }.resolve("$id.png").writeBytes(img.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
        if (System.getenv("CI") != null) log(id, img)
        img.close(); return this
    }

    private fun log(id: String, img: Image) {
        val tw = minOf(1000, img.width); val th = img.height * tw / img.width
        val jpg = Surface.makeRasterN32Premul(tw, th).use { s ->
            s.canvas.drawImageRect(img, Rect.makeWH(img.width.toFloat(), img.height.toFloat()), Rect.makeWH(tw.toFloat(), th.toFloat()), SamplingMode.LINEAR, null, true)
            s.makeImageSnapshot().encodeToData(EncodedImageFormat.JPEG, 55)!!.bytes
        }
        Base64.getEncoder().encodeToString(jpg).chunked(4000).forEach { println("LAYAR|$id|$it") }
    }

    override fun close() = scene.close()
}
