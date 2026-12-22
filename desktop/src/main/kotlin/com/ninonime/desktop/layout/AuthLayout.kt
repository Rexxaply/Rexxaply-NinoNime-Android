package com.ninonime.desktop.layout

/** Ukuran layar masuk: dua kolom (form dan QR) bila jendelanya lega, satu kolom dengan pilihan di atasnya bila sempit. */
data class AuthLayout(val width: Float, val height: Float) {
    val wide = width >= 900 && height >= 560
    val card = if (wide) (width - 80).coerceAtMost(940f) else (width - 32).coerceAtMost(460f)
    val pad = if (wide) 40f else if (width < 480) 20f else 28f
    val qr = if (wide) 208f else (card - 2 * pad).coerceAtMost(220f)

    /** Dinding sampul di latar: lebar tiap sampul dan jumlah kolom, dilebihkan karena dindingnya miring. */
    val poster = (width / 7.5f).coerceIn(118f, 230f)
    val columns = ((width * 1.35f) / (poster + GAP)).toInt() + 1
    /** Sampul per kolom yang cukup untuk satu putaran penuh tanpa celah. */
    val perColumn = ((height * 1.5f + width * .3f) / (poster * 1.45f + GAP)).toInt() + 1

    companion object { const val GAP = 14f }
}
