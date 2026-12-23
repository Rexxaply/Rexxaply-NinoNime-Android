package com.ninonime.desktop.theme

import com.ninonime.app.data.source.drama.DramaShelf
import java.util.concurrent.ConcurrentHashMap

/** Gambar hias kepala halaman, satu per jenis daftar: `resources/ornament`, berkanvas 1000 × 300. */
object Ornaments {
    const val WIDTH = 1000f
    const val HEIGHT = 300f
    private val cache = ConcurrentHashMap<String, List<GlyphLayer>>()

    fun get(name: String): List<GlyphLayer> = cache.getOrPut(name) { SvgLayers.read("/ornament/$name.svg") }

    /** Nama ornamen untuk jenis daftar [kind]. */
    fun of(kind: String): String = when (kind) {
        "season", "anime", "donghua", "drama", "hot", "end", "movie", "genre" -> kind
        DramaShelf.GENRE -> "genre"
        DramaShelf.COUNTRY -> "country"
        else -> DramaShelf.fromKind(kind)?.let { if (it.moviesOnly) "movie" else if (it == DramaShelf.LATEST_SERIES) "series" else "hot" } ?: "series"
    }
}
