package com.ninonime.desktop.images

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect

/**
 * Tempat gambar video dan GIF besar yang dipakai bergiliran. Tanpa ini tiap gambar memesan memori baru (1,6 MB, 24 kali per detik)
 * yang baru dibersihkan jauh kemudian. Tiga tempat cukup: satu sedang digambar layar, satu menunggu, satu diisi.
 */
internal class FrameRing(private val maxWidth: Int = 960) {
    private var slots: List<Bitmap> = emptyList()
    private var next = 0
    private val replace = Paint().apply { blendMode = BlendMode.SRC }

    fun decode(b: ByteArray): ImageBitmap = Image.makeFromEncoded(b).use(::put)

    fun put(img: Image): ImageBitmap {
        val w = minOf(maxWidth, img.width); val h = (img.height.toLong() * w / img.width).toInt().coerceAtLeast(1)
        if (slots.firstOrNull()?.let { it.width != w || it.height != h } != false) slots = List(3) { Bitmap().apply { allocPixels(ImageInfo.makeN32Premul(w, h)) } }
        val to = slots[next]; next = (next + 1) % slots.size
        Canvas(to).use { it.drawImageRect(img, Rect.makeWH(img.width.toFloat(), img.height.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()), FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE), replace, true) }
        to.notifyPixelsChanged()
        return to.asComposeImageBitmap()
    }
}
