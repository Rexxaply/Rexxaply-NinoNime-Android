package com.ninonime.desktop.images

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/** Lebar tepi yang dibuang: penghalus gambar membaca sampai dua piksel di sekitarnya. */
private const val EDGE = 3

/**
 * Gambar bergerak untuk dipasang di Image. Tiap gambarnya dikirim ke memori kartu grafis yang lebih lebar dari gambarnya, dan sisanya berisi data
 * acak. Bila gambarnya diperkecil sampai ke tepi, data itu ikut terbaca dan tampak sebagai titik hitam yang berkedip. Karena itu tepi kanan dan
 * bawahnya tidak dipakai.
 */
@Composable
internal fun edged(img: ImageBitmap, quality: FilterQuality = FilterQuality.High): Painter = remember(img, quality) {
    val cut = if (minOf(img.width, img.height) > EDGE * 8) EDGE else 0
    BitmapPainter(img, IntOffset.Zero, IntSize(img.width - cut, img.height - cut), quality)
}
