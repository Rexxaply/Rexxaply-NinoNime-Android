package androidx.compose.ui.res

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.painter.Painter
import com.ninonime.app.R

/** Gambar vektor rank milik HP (lihat tugas rankIds di build.gradle.kts). */
@Suppress("DEPRECATION")
@Composable
fun painterResource(id: Int): Painter {
    val art = painterResource("rank/${R.names[id]}.xml")
    return remember(art) { Trimmed(art) }
}

/**
 * Satu piksel di tepi kanan dan bawah tidak digambar. Gambar rank bergerak, jadi letaknya pecahan, dan kartu grafis ikut membaca piksel di luar
 * gambarnya. Di PC isinya sisa memori acak yang tampak sebagai titik-titik hitam di sekitar label.
 */
private class Trimmed(private val art: Painter) : Painter() {
    private var alpha = 1f; private var filter: ColorFilter? = null
    override val intrinsicSize get() = art.intrinsicSize
    override fun applyAlpha(alpha: Float): Boolean { this.alpha = alpha; return true }
    override fun applyColorFilter(colorFilter: ColorFilter?): Boolean { filter = colorFilter; return true }
    override fun DrawScope.onDraw() = clipRect(right = size.width - 1f, bottom = size.height - 1f) { with(art) { draw(size, alpha, filter) } }
}
