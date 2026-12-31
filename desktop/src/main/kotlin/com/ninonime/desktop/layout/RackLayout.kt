package com.ninonime.desktop.layout

/** Rak Manga: kartu sorotan dan buku-buku di sampingnya (dp). Di jendela sempit bukunya pindah ke bawah kartu sorotan. */
class RackLayout(m: Metrics) {
    private val room = m.content - 2 * m.pad
    val beside = room >= 720
    val feature = if (beside) (room * .34f).coerceIn(330f, 620f) else room
    val height = if (beside) feature * .64f else (room * .6f).coerceIn(200f, 300f)
    /** Tinggi keterangan di bawah bukunya: chapter satu baris dan judul dua baris. */
    private val text = 14f + m.small * 4.2f
    /** Bidang tempat bukunya berdiri; bersama keterangannya setinggi kartu sorotan. */
    val panel = if (beside) height - text else 190f
    val slot = panel * .84f
    val cover = (panel - 2 * EDGE) * 2 / 3

    companion object { const val EDGE = 13f }
}
