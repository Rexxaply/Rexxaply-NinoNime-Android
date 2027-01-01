package com.ninonime.desktop.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.ninonime.app.ui.common.ChatWalls
import com.ninonime.app.ui.common.NnToast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.math.max

/** Foto latar chat di PC ini. Disimpan di folder data aplikasi, tidak pernah dikirim ke server dan tidak ikut backup pengaturan. */
internal object WallPhoto {
    /** Sisi terpanjangnya; cukup tajam untuk panel chat tanpa memakan banyak memori. */
    private const val SIDE = 1_920
    private const val MAX = 30L * 1024 * 1024
    private fun file() = File(Dirs.data, "latar-chat.jpg")

    /** Muat foto yang tersimpan bila belum ada di memori. */
    suspend fun load() {
        if (ChatWalls.photo != null) return
        ChatWalls.photo = withContext(Dispatchers.IO) { runCatching { file().takeIf { it.length() > 0L }?.readBytes()?.let { b -> Image.makeFromEncoded(b).use { it.toComposeImageBitmap() } } }.getOrNull() }
    }

    /** Membuka jendela pilih berkas, lalu memasang fotonya. */
    suspend fun choose() {
        val f = FilePick.open("Pilih foto latar", "jpg", "jpeg", "png", "webp") ?: return
        val b = try { save(f) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
        if (b != null) ChatWalls.usePhoto(b)
        NnToast.show(if (b != null) "Foto dipasang sebagai latar chat" else "Fotonya tidak bisa dibuka. Coba foto lain.")
    }

    internal suspend fun save(f: File): ImageBitmap? = withContext(Dispatchers.IO) {
        if (f.length() !in 1..MAX) return@withContext null
        Image.makeFromEncoded(f.readBytes()).use { src ->
            val k = minOf(1f, SIDE.toFloat() / max(src.width, src.height)); val w = max(1, (src.width * k).toInt()); val h = max(1, (src.height * k).toInt())
            Surface.makeRasterN32Premul(w, h).use { s ->
                s.canvas.drawImageRect(src, Rect.makeWH(src.width.toFloat(), src.height.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()), FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true)
                s.makeImageSnapshot().use { img ->
                    val out = img.encodeToData(EncodedImageFormat.JPEG, 88)?.use { it.bytes } ?: return@withContext null
                    val tmp = File(Dirs.data, "latar-chat.tmp"); tmp.writeBytes(out)
                    Files.move(tmp.toPath(), file().toPath(), StandardCopyOption.REPLACE_EXISTING)
                    img.toComposeImageBitmap()
                }
            }
        }
    }

    fun drop() { file().delete(); ChatWalls.dropPhoto() }
}
