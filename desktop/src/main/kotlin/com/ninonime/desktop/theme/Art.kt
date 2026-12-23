package com.ninonime.desktop.theme

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image

/** Gambar yang ikut di dalam aplikasi. */
object Art {
    val logo: ImageBitmap by lazy { load("/logo.png") }
    val comics: ImageBitmap by lazy { load("/nk_logo.png") }
    val comicsWord: ImageBitmap by lazy { load("/nk_wordmark.png") }
    val icon: ImageBitmap by lazy { load("/ikon.ico") }
    private fun load(name: String) = Image.makeFromEncoded(Art::class.java.getResourceAsStream(name)!!.readBytes()).toComposeImageBitmap()
}
