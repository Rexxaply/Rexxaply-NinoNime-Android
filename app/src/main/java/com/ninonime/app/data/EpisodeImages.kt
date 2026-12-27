package com.ninonime.app.data

import com.ninonime.app.data.source.hdCoverUrl

/** Pemilihan gambar kartu episode di pemutar (murni, diuji di jvm-tests); yang menggambarnya `ui/cover/EpisodeArt.kt`. */
object EpisodeImages {
    /** Gambar mendatar yang dicoba berurutan: cuplikan episodenya, lalu gambar mendatar judulnya. Habis = sampul judulnya. */
    fun wide(thumb: String, backdrop: String): List<String> = listOf(thumb, backdrop).filter { it.isNotBlank() }.distinct()

    /** Alamat yang dicoba untuk satu gambar: versi besarnya, lalu alamat aslinya. */
    fun tries(url: String): List<String> = listOf(hdCoverUrl(url), url).distinct()

    /** Cukup tajam untuk tempat selebar [placeW] piksel; di bawah separuhnya gambarnya akan tampak pecah. Ukuran yang belum diketahui dianggap cukup. */
    fun sharp(imageW: Int, placeW: Int): Boolean = imageW <= 0 || placeW <= 0 || imageW * 2 >= placeW

    /** Nomor episode ditulis di atas gambar bila gambarnya ([shown], null = sampul) bukan cuplikan episode itu sendiri. */
    fun numbered(shown: String?, thumb: String): Boolean = shown == null || shown != thumb
}
