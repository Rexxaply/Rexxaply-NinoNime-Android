package com.ninonime.app.ui.player

import kotlin.math.roundToInt

/** Satu trek video dari pemutar: [group] dan [track] = indeksnya di `currentTracks`, [res] = kelas resolusi dari [VideoRes.of]. */
data class VideoTrack(val group: Int, val track: Int, val res: Int, val bitrate: Int)

/**
 * Kelas resolusi video (murni, diuji di jvm-tests). Tinggi gambar saja menyesatkan: film layar lebar 1080p dipotong bilah hitamnya menjadi
 * 1920x800, jadi lebarnya ikut dibaca seolah gambarnya 16:9.
 */
object VideoRes {
    private val LADDER = listOf(4320, 2160, 1440, 1080, 720, 576, 540, 480, 432, 360, 240, 144)
    /** Kelonggaran untuk ukuran yang dipotong sedikit (1912x796, 852x354). */
    private const val TOLERANCE = 0.97

    /** 1920x800 → 1080, 1280x534 → 720, 1080x1920 (tegak) → 1080. Lebar tidak diketahui = tinggi apa adanya; keduanya tidak diketahui = 0. */
    fun of(width: Int, height: Int): Int {
        if (height <= 0) return 0
        if (width <= 0) return height
        val lines = maxOf(minOf(width, height), (maxOf(width, height) * 9 / 16.0).roundToInt())
        return LADDER.firstOrNull { lines >= it * TOLERANCE } ?: lines
    }

    /** Isi lembar "Pilih Resolusi": tiap kelas sekali, dari yang tertinggi; bila beberapa trek sekelas, yang bitrate-nya paling besar. */
    fun choices(tracks: List<VideoTrack>): List<VideoTrack> =
        tracks.filter { it.res > 0 }.groupBy { it.res }.values.map { same -> same.maxBy { it.bitrate } }.sortedByDescending { it.res }

    /**
     * Ukuran layar (sisi panjang, sisi pendek) yang dipakai mode Otomatis. ExoPlayer tidak memilih gambar yang lebih besar dari layarnya, jadi
     * tablet 1280x800 mentok di 720p; layar kecil dianggap 1080p.
     */
    fun autoViewport(width: Int, height: Int): Pair<Int, Int> = maxOf(width, height, 1920) to maxOf(minOf(width, height), 1080)
}
