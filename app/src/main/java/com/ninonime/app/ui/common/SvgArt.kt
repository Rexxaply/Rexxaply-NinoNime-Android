package com.ninonime.app.ui.common

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ninonime.app.ui.theme.Nn

/** Satu lapis gambar; [accent] = memakai warna khas, selain itu warna utama. */
class SvgLayer(val path: Path, val accent: Boolean, val alpha: Float)

/**
 * Ikon dua warna dan ornamen kepala halaman, berkas yang sama dengan NinoNime PC (`assets/glyph` berkanvas 24, `assets/ornament` berkanvas
 * 1000 × 300). Tiap `<path>` berkelas "main" atau "accent", boleh punya `opacity` dan `transform`; warnanya ditentukan saat dipakai.
 */
object SvgArt {
    private val tag = Regex("<path\\b[^>]*/>")
    private val step = Regex("(rotate|translate|scale)\\(([^)]*)\\)")
    private val cache = HashMap<String, List<SvgLayer>>()

    /** Kosong bila berkasnya tidak ada. */
    fun get(ctx: Context, file: String): List<SvgLayer> = cache.getOrPut(file) {
        val svg = runCatching { ctx.assets.open("$file.svg").bufferedReader().use { it.readText() } }.getOrNull() ?: return@getOrPut emptyList()
        tag.findAll(svg).map { layer(it.value) }.toList()
    }

    private fun layer(text: String): SvgLayer {
        fun attr(name: String) = Regex("\\b$name=\"([^\"]*)\"").find(text)?.groupValues?.get(1).orEmpty()
        val path = PathParser().parsePathString(attr("d")).toPath().apply { fillType = PathFillType.EvenOdd }
        val moves = step.findAll(attr("transform")).toList()
        if (moves.isNotEmpty()) path.transform(Matrix().apply {
            for (m in moves) {
                val v = m.groupValues[2].trim().split(Regex("[ ,]+")).map { it.toFloat() }
                when (m.groupValues[1]) {
                    "translate" -> translate(v[0], v.getOrElse(1) { 0f })
                    "scale" -> scale(v[0], v.getOrElse(1) { v[0] })
                    else -> { val x = v.getOrElse(1) { 0f }; val y = v.getOrElse(2) { 0f }; translate(x, y); rotateZ(v[0]); translate(-x, -y) }
                }
            }
        })
        return SvgLayer(path, attr("class") == "accent", attr("opacity").toFloatOrNull() ?: 1f)
    }
}

/** Ikon dua warna. */
@Composable
fun Glyph(name: String, accent: Color, modifier: Modifier = Modifier, size: Dp = 24.dp, main: Color = Nn.Tx) {
    val ctx = LocalContext.current
    val layers = remember(name) { SvgArt.get(ctx, "glyph/$name") }
    Canvas(modifier.size(size)) { scale(this.size.width / 24f, Offset.Zero) { layers.forEach { drawPath(it.path, if (it.accent) accent else main, it.alpha) } } }
}

/** Ornamen setinggi tempatnya; [shift] = bagian kiri gambar (0..1) yang dilewati, supaya hiasan utamanya masuk ke layar sempit. */
@Composable
fun Ornament(name: String, accent: Color, modifier: Modifier = Modifier, shift: Float = 0f) {
    val ctx = LocalContext.current
    val layers = remember(name) { SvgArt.get(ctx, "ornament/$name") }
    Spacer(modifier.clipToBounds().drawWithCache {
        val k = size.height / 300f
        // layar lebar (tablet) memuat seluruh gambarnya, jadi tidak perlu digeser
        val left = -minOf(shift * 1000f * k, (1000f * k - size.width).coerceAtLeast(0f))
        onDrawBehind { translate(left) { scale(k, Offset.Zero) { layers.forEach { drawPath(it.path, if (it.accent) accent else Color.White, it.alpha) } } } }
    })
}
