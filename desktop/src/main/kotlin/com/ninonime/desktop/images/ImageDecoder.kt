package com.ninonime.desktop.images

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import kotlin.math.max
import kotlin.math.roundToInt

/** Berkas gambar → bitmap seukuran tempatnya. Gambar yang jauh lebih besar dari kartunya dikecilkan dulu: hemat memori dan lebih halus. */
object ImageDecoder {
    private val smooth = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)

    fun decode(b: ByteArray, width: Int): ImageBitmap = Image.makeFromEncoded(b).use { img ->
        if (img.width <= width) img.toComposeImageBitmap() else resize(img, width, null)
    }

    /** Versi buram kecil untuk latar banner; diperbesar saat digambar. */
    fun blurred(b: ByteArray): ImageBitmap = Image.makeFromEncoded(b).use { img -> resize(img, 96, ImageFilter.makeBlur(5f, 5f, FilterTileMode.CLAMP)) }

    private fun resize(img: Image, width: Int, filter: ImageFilter?): ImageBitmap {
        val h = max(1, (img.height.toFloat() * width / img.width).roundToInt())
        return Surface.makeRasterN32Premul(width, h).use { s ->
            val to = Rect.makeWH(width.toFloat(), h.toFloat())
            val from = Rect.makeWH(img.width.toFloat(), img.height.toFloat())
            if (filter == null) s.canvas.drawImageRect(img, from, to, smooth, null, true)
            else {
                s.canvas.saveLayer(to, Paint().apply { imageFilter = filter })
                s.canvas.drawImageRect(img, from, to, smooth, null, true)
                s.canvas.restore()
            }
            s.makeImageSnapshot().use { it.toComposeImageBitmap() }
        }
    }
}
