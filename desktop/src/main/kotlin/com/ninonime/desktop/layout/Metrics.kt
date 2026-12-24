package com.ninonime.desktop.layout

import androidx.compose.runtime.staticCompositionLocalOf
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Bentuk jendela, dari yang paling sempit ke yang paling lebar. */
enum class WindowMode { COMPACT, SMALL, MEDIUM, WIDE }

/** Kartu per baris dan lebar tiap kartunya (dp). */
data class Fit(val count: Int, val width: Float)

/**
 * Semua ukuran tampilan dihitung di sini dari lebar dan tinggi jendela (dp), jadi tiap seksi tidak menebak sendiri.
 * Murni angka, tanpa Compose UI: diuji di MetricsTest.
 */
data class Metrics(val width: Float, val height: Float) {
    val mode = when { width < 640 -> WindowMode.COMPACT; width < 1040 -> WindowMode.SMALL; width < 1680 -> WindowMode.MEDIUM; else -> WindowMode.WIDE }
    val compact get() = mode == WindowMode.COMPACT
    val topBar = 48f
    val sideNav = when (mode) { WindowMode.COMPACT -> 0f; WindowMode.SMALL -> 72f; WindowMode.MEDIUM -> 80f; WindowMode.WIDE -> SIDE_FULL }
    /** Menu samping hanya ikon; melebar menutupi halaman saat didekati kursor. */
    val sideFloats = mode == WindowMode.SMALL || mode == WindowMode.MEDIUM
    val bottomNav = if (mode == WindowMode.COMPACT) 60f else 0f

    /** Lebar dan tinggi tempat isi halaman. */
    val content = width - sideNav
    val body = height - topBar - bottomNav
    val pad = (content * .022f).coerceIn(14f, 60f)
    val gap = (content * .0125f).coerceIn(10f, 26f)
    val section = (content * .019f).coerceIn(18f, 44f)
    val radius = (content * .011f).coerceIn(10f, 20f)

    val h2 = (14f + content * .0062f).coerceIn(18f, 34f)
    val text = (11.8f + content * .0024f).coerceIn(14f, 23f)
    val small = (11.6f + content * .0016f).coerceIn(12.5f, 19f)
    val button = (40f + content * .006f).coerceIn(44f, 62f)

    private val poster = when (mode) { WindowMode.COMPACT -> 118f; WindowMode.SMALL -> 136f; WindowMode.MEDIUM -> 152f; WindowMode.WIDE -> 170f } + max(0f, width - 1920) * .035f

    /** Bilangan bulat kartu yang memenuhi baris: tidak ada kartu yang terpotong di tepi. */
    private fun fit(want: Float, least: Int): Fit {
        val room = content - 2 * pad
        val n = max(least, ((room + gap) / (want + gap)).roundToInt())
        return Fit(n, (room - gap * (n - 1)) / n)
    }
    val posters = fit(poster, 3)
    val wides = fit(poster * 1.95f, 2)
    /** Kartu besar Update Terbaru. */
    val updates = fit(poster * 2.7f, 1)
    /** Baris ringkas (jadwal), kartu peringkat, layar lebar 16:9, dan tiket film. */
    val tiles = fit(poster * 2f, 1)
    /** Kartu lanjut baca: sampul, judul, dan tombol harus tetap muat di jendela sempit. */
    val reads = fit(max(poster * 2f, 300f), 1)
    val ranks = fit(poster * 1.5f, 2)
    val screens = fit(poster * 2.15f, 1)
    val tickets = fit(poster * 2.5f, 1)
    val episodes = fit(poster * 1.5f, 2).let { if (it.count > 6) Fit(6, (content - 2 * pad - gap * 5) / 6) else it }

    val detailPoster = if (compact) (content * .46f).coerceIn(140f, 210f) else min(content * .19f, body * .48f).coerceIn(150f, 420f)
    val detailTitle = if (compact) 25f else (content * .032f).coerceIn(26f, 72f)

    companion object {
        /** Bagian atas jendela yang bisa digeser seperti bilah judul. */
        const val TITLE = 48f
        /** Lebar menu samping yang terbuka penuh. */
        const val SIDE_FULL = 236f
        fun of(width: Float, height: Float) = Metrics(width, height)

        /** Ukuran untuk panel selebar [content] di dalam halaman: kartunya dihitung dari lebar panel itu, bukan dari jendelanya. */
        fun inside(content: Float, height: Float): Metrics =
            listOf(0f, 72f, 80f, SIDE_FULL).map { side -> side to of(content + side, height) }.first { (side, m) -> m.sideNav == side }.second
    }
}

val LocalMetrics = staticCompositionLocalOf { Metrics.of(1440f, 900f) }
