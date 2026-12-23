package com.ninonime.desktop.images

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import kotlin.math.max
import kotlin.math.min

/** Warna yang paling terasa dari sebuah sampul (dari versi buramnya yang kecil), dijaga cukup terang dan pekat untuk dipakai sebagai cahaya. */
object Tone {
    fun of(img: ImageBitmap): Color {
        val px = IntArray(img.width * img.height).also { img.readPixels(it) }
        var r = 0f; var g = 0f; var b = 0f; var sum = 0f
        for (i in px.indices step 7) {
            val c = px[i]; val x = (c shr 16 and 255) / 255f; val y = (c shr 8 and 255) / 255f; val z = (c and 255) / 255f
            // piksel berwarna dihitung lebih berat daripada abu-abu, hitam, dan putih
            val w = .02f + (max(x, max(y, z)) - min(x, min(y, z)))
            r += x * w; g += y * w; b += z * w; sum += w
        }
        return lift(r / sum, g / sum, b / sum)
    }

    internal fun lift(r: Float, g: Float, b: Float): Color {
        val hsb = java.awt.Color.RGBtoHSB((r * 255).toInt().coerceIn(0, 255), (g * 255).toInt().coerceIn(0, 255), (b * 255).toInt().coerceIn(0, 255), null)
        return Color(java.awt.Color.HSBtoRGB(hsb[0], (hsb[1] * 1.35f).coerceAtMost(.8f), hsb[2].coerceIn(.55f, .9f)))
    }
}
