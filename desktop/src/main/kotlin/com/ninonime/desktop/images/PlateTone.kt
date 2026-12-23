package com.ninonime.desktop.images

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.ninonime.app.data.CosmeticItem
import com.ninonime.app.data.Cosmetics
import com.ninonime.app.data.ProfileThemeMath
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Warna latar nameplate, dengan aturan yang sama seperti di HP: pilihan admin bila ada, selain itu warna dominan gambarnya. */
object PlateTone {
    private val known = ConcurrentHashMap<String, Color>()
    private val one = Mutex()

    fun cached(item: CosmeticItem): Color? = known[item.id]

    suspend fun of(item: CosmeticItem, art: ImageBitmap): Color? {
        known[item.id]?.let { return it }
        // satu permintaan untuk semua baris yang tampil bersamaan
        val picked = one.withLock { Cosmetics.nameplateColors() }[item.id]?.let { ProfileThemeMath.parse(it) }
        val c = picked?.let { Color(0xFF000000.toInt() or it) } ?: average(art) ?: return null
        known[item.id] = c; return c
    }

    /** Rata-rata berbobot kepekatan alfa; null bila gambarnya hampir kosong. */
    internal fun average(img: ImageBitmap): Color? {
        val px = IntArray(img.width * img.height).also { img.readPixels(it) }
        var r = 0.0; var g = 0.0; var b = 0.0; var sum = 0.0
        for (i in px.indices step 3) {
            val c = px[i]; val a = (c ushr 24) / 255.0; if (a < .15) continue
            r += (c shr 16 and 255) * a; g += (c shr 8 and 255) * a; b += (c and 255) * a; sum += a
        }
        return if (sum < 4) null else Color((r / sum).toInt(), (g / sum).toInt(), (b / sum).toInt())
    }

    /** Hampir hitam di kiri tempat tulisan, makin pekat ke kanan tempat gambarnya. */
    fun shades(c: Color): List<Color> {
        val hsv = java.awt.Color.RGBtoHSB((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt(), null)
        val h = hsv[0] * 360f % 360f; val s = (hsv[1] * 1.1f).coerceAtMost(1f)
        return listOf(Color.hsv(h, s * .25f, .08f), Color.hsv(h, s * .75f, .17f), Color.hsv(h, s * .85f, .30f))
    }
}
