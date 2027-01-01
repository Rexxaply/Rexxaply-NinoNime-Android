package com.ninonime.desktop.theme

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.ninonime.app.data.Mascot
import org.jetbrains.skia.Image

/** Gambar yang ikut di dalam aplikasi. */
object Art {
    val logo: ImageBitmap by lazy { load("/logo.png") }
    val comics: ImageBitmap by lazy { load("/nk_logo.png") }
    val comicsWord: ImageBitmap by lazy { load("/nk_wordmark.png") }
    val icon: ImageBitmap by lazy { load("/ikon.ico") }
    private val poses = java.util.concurrent.ConcurrentHashMap<Mascot, ImageBitmap>()
    fun mascot(m: Mascot): ImageBitmap = poses.getOrPut(m) { load("/maskot/${m.file}.webp") }
    private fun load(name: String) = Image.makeFromEncoded(Art::class.java.getResourceAsStream(name)!!.readBytes()).toComposeImageBitmap()
}
