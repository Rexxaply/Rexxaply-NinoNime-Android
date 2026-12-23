package com.ninonime.app.data

import androidx.compose.ui.graphics.ImageBitmap
import com.ninonime.desktop.account.Upload

/** Foto di chat/komentar: nama berkas di R2 dan ukuran aslinya. */
data class Photo(val key: String, val w: Int, val h: Int) {
    val url: String get() = StickerConfig.url(key)
    /** Lebar/tinggi; 1 bila ukuran tidak diketahui. */
    val ratio: Float get() = if (w > 0 && h > 0) (w.toFloat() / h).coerceIn(0.4f, 2.5f) else 1f
}

/** Foto yang sudah dikompres di PC, belum diunggah. [image] = pratinjau kecilnya. */
class PendingPhoto(val image: ImageBitmap, val webp: ByteArray, val w: Int, val h: Int)

object Media {
    suspend fun put(webp: ByteArray, kind: String): String = Upload.webp(webp, kind)
    suspend fun upload(p: PendingPhoto, kind: String): Photo = Photo(put(p.webp, kind), p.w, p.h)
    suspend fun remove(key: String) = Upload.removeKey(key)
}
