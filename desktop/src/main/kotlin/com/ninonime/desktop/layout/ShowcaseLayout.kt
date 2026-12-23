package com.ninonime.desktop.layout

/**
 * Etalase Donghua: satu judul besar di kiri dan dua baris sampul kecil di kanan (dp). Lebar sisi kiri mengisi sisanya,
 * jadi sampul di kanan selalu utuh.
 */
class ShowcaseLayout(m: Metrics, items: Int) {
    private val room = m.content - 2 * m.pad
    /** Di jendela sempit etalasenya diganti baris biasa. */
    val fits = room >= 720 && items >= 4
    val height = (room * .27f).coerceIn(280f, 520f)
    val gap = m.gap
    val thumbH = (height - gap) / 2
    val thumbW = thumbH * 2 / 3
    val columns = ((room * .56f + gap) / (thumbW + gap)).toInt().coerceIn(2, (items + 1) / 2)
    val shown = minOf(items, columns * 2)
    val left = room - columns * (thumbW + gap)
}
