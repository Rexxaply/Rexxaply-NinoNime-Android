package com.ninonime.app.data.source.tap2play

/**
 * Aturan prioritas sumber Drama & Film (murni, diuji di jvm-tests): hasil Tap2Play (sumber utama) yang tidak kosong
 * selalu menang; kosong/gagal/lambat (null) jatuh ke sumber cadangan (IDLIX) tanpa menambah waktu tunggu.
 */
object Tap2PlayFirst {
    /** true bila hasil Tap2Play layak dipakai (tidak kosong); false = pakai cadangan. */
    fun <T> wins(tp: List<T>?): Boolean = !tp.isNullOrEmpty()

    /** Daftar yang dipakai: hasil Tap2Play bila ada isinya, selain itu cadangan. */
    fun <T> choose(tp: List<T>?, fallback: List<T>): List<T> = if (tp.isNullOrEmpty()) fallback else tp
}
