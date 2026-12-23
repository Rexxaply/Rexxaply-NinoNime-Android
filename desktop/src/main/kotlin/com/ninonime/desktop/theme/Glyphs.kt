package com.ninonime.desktop.theme

import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.vector.PathParser
import java.util.concurrent.ConcurrentHashMap

/** Satu lapis gambar; [accent] = memakai warna khas, selain itu warna utama. */
class GlyphLayer(val path: Path, val accent: Boolean)

/**
 * Ikon dua warna buatan sendiri: berkas SVG berkanvas 24 di `resources/glyph`, digambar mengikuti bentuk seksinya (lentera, tiket, pita film).
 * Tiap `<path>` berkelas "main" atau "accent"; warnanya ditentukan saat dipakai, jadi isi `fill` di berkasnya hanya untuk pratinjau.
 */
object Glyphs {
    const val SIZE = 24f
    private val cache = ConcurrentHashMap<String, List<GlyphLayer>>()
    private val tag = Regex("<path\\b[^>]*/>")
    private val step = Regex("(rotate|translate|scale)\\(([^)]*)\\)")

    fun has(name: String) = get(name).isNotEmpty()

    /** Kosong bila berkasnya tidak ada. */
    fun get(name: String): List<GlyphLayer> = cache.getOrPut(name) {
        val svg = Glyphs::class.java.getResource("/glyph/$name.svg")?.readText() ?: return@getOrPut emptyList()
        tag.findAll(svg).map { layer(it.value) }.toList()
    }

    private fun layer(text: String): GlyphLayer {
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
        return GlyphLayer(path, attr("class") == "accent")
    }
}
