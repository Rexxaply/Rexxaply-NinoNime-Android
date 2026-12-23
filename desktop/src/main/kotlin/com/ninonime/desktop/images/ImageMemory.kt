package com.ninonime.desktop.images

import androidx.compose.ui.graphics.ImageBitmap

/** Bitmap yang sedang dipakai, paling banyak [maxBytes]; yang paling lama tidak dipakai dibuang lebih dulu. */
class ImageMemory(private val maxBytes: Long) {
    private val map = LinkedHashMap<String, ImageBitmap>(64, .75f, true)
    private var size = 0L
    private fun bytes(b: ImageBitmap) = b.width.toLong() * b.height * 4

    @Synchronized fun get(key: String): ImageBitmap? = map[key]
    @Synchronized fun put(key: String, b: ImageBitmap) {
        map.put(key, b)?.let { size -= bytes(it) }
        size += bytes(b); trim(maxBytes, key)
    }
    /** Menyisakan paling banyak [to] byte; [but] tidak ikut dibuang. */
    @Synchronized fun trim(to: Long, but: String? = null) {
        val it = map.entries.iterator()
        while (size > to && it.hasNext()) { val e = it.next(); if (e.key == but) continue; size -= bytes(e.value); it.remove() }
    }
    @Synchronized fun bytes() = size
}
