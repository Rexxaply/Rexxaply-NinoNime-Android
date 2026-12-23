package com.ninonime.desktop.theme

import java.util.concurrent.ConcurrentHashMap

/** Ikon dua warna buatan sendiri: berkas SVG berkanvas 24 di `resources/glyph`, digambar mengikuti bentuk seksinya (lentera, tiket, pita film). */
object Glyphs {
    const val SIZE = 24f
    private val cache = ConcurrentHashMap<String, List<GlyphLayer>>()

    fun has(name: String) = get(name).isNotEmpty()

    /** Kosong bila berkasnya tidak ada. */
    fun get(name: String): List<GlyphLayer> = cache.getOrPut(name) { SvgLayers.read("/glyph/$name.svg") }
}
