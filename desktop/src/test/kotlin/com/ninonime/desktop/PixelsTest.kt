package com.ninonime.desktop

import com.ninonime.desktop.images.ImageDecoder
import com.ninonime.desktop.images.ImageFetch
import com.ninonime.desktop.images.ImageStore
import com.ninonime.desktop.images.Motion
import com.ninonime.desktop.images.Pixels
import com.ninonime.desktop.komik.PageStore
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Surface

/** Berkas kecil yang isinya raksasa ditolak sebelum diurai. */
class PixelsTest {
    /** WebP polos 16.383 x 16.383, hanya 38 byte. */
    private val webp = Base64.getDecoder().decode("UklGRh4AAABXRUJQVlA4TBEAAAAv/r//DwdQj1IUpf+BiOh/AAA=")
    /** GIF berkanvas 20.000 x 20.000, 43 byte. */
    private val gif = Base64.getDecoder().decode("R0lGODlhIE4gToAAAAAAAP///yH5BAAAAAAALAAAAAABAAEAAAICRAEAOw==")
    private fun png(w: Int, h: Int) = Surface.makeRasterN32Premul(w, h).use { s -> s.makeImageSnapshot().use { it.encodeToData(EncodedImageFormat.PNG)!!.bytes } }

    @Test fun batas() {
        assertTrue(Pixels.fits(8_000, 5_000, Pixels.STILL)); assertFalse(Pixels.fits(8_001, 5_000, Pixels.STILL))
        assertFalse(Pixels.fits(65_535, 65_535, Pixels.PAGE)); assertFalse(Pixels.fits(0, 10, Pixels.STILL))
    }

    @Test fun gambarRaksasaDitolak() {
        for (b in listOf(webp, gif)) {
            assertFailsWith<IllegalArgumentException> { ImageDecoder.decode(b, 360) }
            assertFailsWith<IllegalArgumentException> { ImageDecoder.blurred(b) }
            assertFailsWith<IllegalArgumentException> { PageStore.decode(b, 800) }
        }
    }

    @Test fun stikerRaksasaTidakDiputar() = runBlocking {
        val old = ImageStore.fetch; var shown = 0
        try {
            for (b in listOf(webp, gif)) { ImageStore.fetch = ImageFetch { b }; assertFailsWith<IllegalArgumentException> { Motion.play("https://contoh/raksasa-${b.size}", move = true, once = true) { shown++ } } }
        } finally { ImageStore.fetch = old }
        assertEquals(0, shown)
    }

    @Test fun gambarBiasaTetapTerbuka() {
        assertEquals(360, ImageDecoder.decode(png(1_600, 1_200), 360).width)
        assertEquals(800, PageStore.decode(png(800, 15_000), 800).width)
    }
}
