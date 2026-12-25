package com.ninonime.desktop.social

import com.ninonime.app.data.ApiError
import com.ninonime.app.data.PendingPhoto
import com.ninonime.desktop.images.ImageDecoder
import com.ninonime.desktop.platform.FilePick
import java.awt.RenderingHints
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

/** Menyiapkan foto untuk chat dan komentar dengan batas yang sama seperti di HP: berkas asli 30 MB, hasil WebP sekitar 300 KB. */
internal object Photos {
    private const val MAX = 30L * 1024 * 1024
    private val ENDS = arrayOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

    /** Jendela pilih berkas; dipanggil dari utas tampilan. */
    fun choose(): File? = FilePick.open("Pilih foto", *ENDS)

    suspend fun prepare(f: File): PendingPhoto {
        if (f.length() > MAX) throw ApiError("Foto terlalu besar, maksimal 30 MB.")
        return pack(withContext(Dispatchers.IO) { f.readBytes() })
    }

    suspend fun pack(b: ByteArray): PendingPhoto = withContext(Dispatchers.Default) {
        val out = runCatching { Image.makeFromEncoded(b).use(::shrink) }.getOrNull() ?: throw ApiError("Foto tidak bisa dibuka.")
        val (w, h) = Image.makeFromEncoded(out).use { it.width to it.height }
        PendingPhoto(ImageDecoder.decode(out, 360), out, w, h)
    }

    /** Mutunya diturunkan dulu, lalu ukurannya; null bila tetap terlalu besar. */
    private fun shrink(src: Image): ByteArray? {
        for (side in intArrayOf(1600, 1280, 1024, 800)) {
            val k = minOf(1f, side.toFloat() / max(src.width, src.height))
            val w = max(1, (src.width * k).toInt()); val h = max(1, (src.height * k).toInt())
            val found = Surface.makeRasterN32Premul(w, h).use { s ->
                s.canvas.drawImageRect(src, Rect.makeWH(src.width.toFloat(), src.height.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()), FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true)
                s.makeImageSnapshot().use { img ->
                    listOf(82, 74, 64, 54).firstNotNullOfOrNull { q -> img.encodeToData(EncodedImageFormat.WEBP, q)?.use { it.bytes }?.takeIf { it.size <= 320_000 || q == 54 && it.size <= 550_000 } }
                }
            }
            if (found != null) return found
        }
        return null
    }

    /** Gambar yang sedang disalin (tangkapan layar, gambar dari peramban, atau satu berkas foto); null = isinya bukan gambar. */
    fun copied(): ByteArray? = runCatching {
        val t = Toolkit.getDefaultToolkit().systemClipboard.getContents(null) ?: return null
        if (t.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) return files(t).singleOrNull()?.takeIf { photo(it) && it.length() <= MAX }?.readBytes()
        drawn(t)
    }.getOrNull()

    /** Yang diseret mungkin sebuah foto; isinya baru dibaca saat dilepas. */
    fun droppable(t: Transferable) = t.isDataFlavorSupported(DataFlavor.javaFileListFlavor) || t.isDataFlavorSupported(DataFlavor.imageFlavor)

    /** Cara menyiapkan foto pertama dari yang dilepas ke aplikasi; null = tidak ada fotonya. */
    fun dropped(t: Transferable): (suspend () -> PendingPhoto)? = runCatching<(suspend () -> PendingPhoto)?> {
        val f = if (t.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) files(t).firstOrNull(::photo) else null
        if (f != null) return { prepare(f) }
        val b = drawn(t) ?: return null
        return { pack(b) }
    }.getOrNull()

    private fun photo(f: File) = f.extension.lowercase() in ENDS
    private fun files(t: Transferable) = (t.getTransferData(DataFlavor.javaFileListFlavor) as? List<*>).orEmpty().filterIsInstance<File>()

    /** Gambar tanpa berkas, misalnya tangkapan layar. */
    private fun drawn(t: Transferable): ByteArray? {
        if (!t.isDataFlavorSupported(DataFlavor.imageFlavor)) return null
        val img = t.getTransferData(DataFlavor.imageFlavor) as? java.awt.Image ?: return null
        val b = BufferedImage(img.getWidth(null), img.getHeight(null), BufferedImage.TYPE_INT_RGB)
        b.createGraphics().apply { setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY); drawImage(img, 0, 0, null); dispose() }
        return ByteArrayOutputStream().also { ImageIO.write(b, "png", it) }.toByteArray()
    }
}
