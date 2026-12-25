package com.ninonime.desktop.images

import org.jetbrains.skia.Image

/**
 * Batas jumlah piksel sebelum gambar dari internet diurai. Ukuran berkas tidak cukup sebagai pegangan: gambar polos 16.383 x 16.383 muat dalam
 * 38 byte, tetapi memakan lebih dari 1 GB begitu dibuka. Membaca lebar dan tingginya saja belum mengurai isinya.
 */
internal object Pixels {
    /** Sampul, foto, banner diam. */
    const val STILL = 40_000_000L
    /** Stiker, GIF, dan bingkai: isinya disalin beberapa kali selama diputar. */
    const val MOVING = 16_000_000L
    /** Halaman komik; manhwa bisa sangat panjang. */
    const val PAGE = 120_000_000L

    fun fits(width: Int, height: Int, max: Long) = width > 0 && height > 0 && width.toLong() * height <= max
    fun check(width: Int, height: Int, max: Long) = require(fits(width, height, max)) { "gambar $width x $height piksel terlalu besar" }

    /** Membuka [b]; melempar bila bukan gambar atau melebihi [max]. */
    fun open(b: ByteArray, max: Long = STILL): Image {
        val img = Image.makeFromEncoded(b)
        try { check(img.width, img.height, max) } catch (e: IllegalArgumentException) { img.close(); throw e }
        return img
    }
}
