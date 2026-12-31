package com.ninonime.desktop.layout

/** Panggung Anime: poster depan, keterangan di sampingnya, lalu poster berikutnya yang lebih kecil (dp). */
class StageLayout(m: Metrics) {
    private val room = m.content - 2 * m.pad
    /** Di jendela sempit panggungnya diganti baris biasa. */
    val fits = room >= 640
    /** Dibatasi tinggi jendela, supaya posternya selalu terlihat utuh bersama judul raknya. */
    val height = minOf(room * .28f, m.body * .6f).coerceIn(240f, 560f)
    val poster = height * 2 / 3
    val gap = m.gap
    val panel = (room * .32f).coerceIn(250f, 620f)
    /** Ruang yang tersisa untuk poster berikutnya. */
    val rest = room - poster - panel - 3 * gap

    companion object { /** Besar poster yang belum mendapat giliran. */ const val SMALL = .8f }
}
