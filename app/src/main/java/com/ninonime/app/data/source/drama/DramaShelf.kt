package com.ninonime.app.data.source.drama

/**
 * Rak di Hub Drama (DramaHubScreen) dan grid "Lihat semua"-nya. Berkas MURNI (tanpa API Android) supaya pemetaan `kind ↔ rak` diuji di JVM.
 *
 * Grid "Lihat semua" memakai rute kategori yang sudah ada (`cat/{kind}/…`) dengan `kind` = [kind] (mis. "drama-jp"); `kind == "drama"`
 * (tanpa akhiran) adalah Hub itu sendiri. Urutan nilai = urutan rak di Hub.
 *
 * @property key akhiran kind (stabil; jangan diubah karena tersimpan di cache halaman kategori).
 * @property title judul rak / kepala grid.
 * @property sub keterangan singkat rak.
 * @property moviesOnly true = rak hanya berisi film (saringan Series/Film disembunyikan, label kartu "Film").
 */
/** Satu genre di daftar Genre Pilihan Hub Drama. [name] = nama tampil sekaligus kunci ke `DramaSource.getByGenre` (dicocokkan tanpa memandang huruf besar/kecil). */
data class DramaGenre(val slug: String, val name: String)

/**
 * Satu negara di seksi "Jelajahi Negara" Hub Drama. [code] = kode ISO-2 huruf besar, dikirim apa adanya ke filter `country=` sumber
 * (sama dengan rak Top Jepang/Korea); [name] = nama tampil; [flag] = emoji bendera dari [code].
 */
data class DramaCountry(val code: String, val name: String) {
    val flag: String get() = DramaCountries.flagOf(code)
}

object DramaCountries {
    /** Urutan tampil. "Barat" = Amerika Serikat (`US`). Taiwan/Hong Kong belum dimasukkan: dukungan filternya belum terkonfirmasi. */
    val ALL: List<DramaCountry> = listOf(
        DramaCountry("ID", "Indonesia"), DramaCountry("KR", "Korea"), DramaCountry("JP", "Jepang"), DramaCountry("US", "Barat"),
        DramaCountry("IN", "India"), DramaCountry("CN", "China"), DramaCountry("TH", "Thailand"),
    )

    /** Negara dari kode (tanpa memandang huruf besar/kecil); null bila tak dikenal. */
    fun byCode(code: String): DramaCountry? = ALL.firstOrNull { it.code.equals(code.trim(), true) }

    /** Kode ISO-2 valid (dua huruf) dalam huruf besar, atau null. Penjaga sebelum kode masuk ke alamat permintaan. */
    fun clean(code: String): String? = code.trim().uppercase().takeIf { it.length == 2 && it.all { c -> c in 'A'..'Z' } }

    /**
     * Nama negara yang dipakai filter `country=` MovieBox (`/subject/filter`), mis. `ID` → "Indonesia".
     * null = kode tak didukung MovieBox (pemanggilan filter dilewati). Diuji `jvm-tests`.
     */
    fun movieBoxName(code: String): String? = MOVIEBOX_NAMES[clean(code)]

    /** Hanya negara di [ALL] yang punya nama MovieBox; sengaja tanpa Taiwan/Hong Kong (filternya kosong). */
    private val MOVIEBOX_NAMES = mapOf(
        "ID" to "Indonesia", "KR" to "Korea", "JP" to "Japan", "US" to "United States",
        "IN" to "India", "CN" to "China", "TH" to "Thailand",
    )

    /** Emoji bendera dari kode ISO-2 (dua huruf "regional indicator"); kosong bila kode tidak valid. */
    fun flagOf(code: String): String {
        val c = clean(code) ?: return ""
        return c.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
    }
}

/**
 * Gerbang rilis Drama (murni, diuji di JVM). Terbuka penuh bila build DEV atau sudah dirilis ([released]);
 * selain itu Drama hanya tampil sebagai teaser "Coming Soon". Bukan soal sumber nyata ada atau tidak: itu urusan `DramaConfig.live`.
 */
object DramaGate {
    fun open(dev: Boolean, released: Boolean): Boolean = dev || released
    fun teaser(dev: Boolean, released: Boolean): Boolean = !open(dev, released)
}

enum class DramaShelf(val key: String, val title: String, val sub: String, val moviesOnly: Boolean = false) {
    TRENDING("trending", "Lagi Trend Sekarang", "Paling banyak ditonton minggu ini"),
    TOP_JAPAN("jp", "Top Drama Jepang", "Drama Jepang dengan skor tertinggi"),
    TOP_KOREA("kr", "Top Drama Korea", "Drama Korea dengan skor tertinggi"),
    BOX_MOVIES("box", "Box Movies", "Film terlaris dan paling ramai dibicarakan", moviesOnly = true),
    LATEST_SERIES("series", "Series Terbaru", "Seri yang baru rilis atau baru update"),
    LATEST_MOVIES("movies", "Film Terbaru", "Film yang baru rilis", moviesOnly = true);

    /** Kind halaman "Lihat semua" rak ini, mis. "drama-jp". */
    val kind: String get() = PREFIX + key

    companion object {
        /** Kind Hub Drama. */
        const val HUB = "drama"
        const val PREFIX = "drama-"
        /** Kind grid Drama terfilter genre; nama genre dibawa di parameter `name` rute (`Browse.q`). */
        const val GENRE = "drama-genre"
        /** Kind grid Drama hasil pencarian; kata kunci dibawa di parameter `name` rute (`Browse.q`). */
        const val SEARCH = "drama-search"
        /** Kind grid Drama terfilter negara; kode ISO-2 dibawa di parameter `name` rute (`Browse.q`). */
        const val COUNTRY = "drama-country"
        /** Jumlah judul di banner Trending. */
        const val BANNER = 5

        /** Rak dari kind ("drama-jp" → [TOP_JAPAN]); null untuk Hub ("drama") atau kind lain/tak dikenal. */
        fun fromKind(kind: String): DramaShelf? =
            if (!kind.startsWith(PREFIX)) null else kind.removePrefix(PREFIX).let { k -> values().firstOrNull { it.key == k } }

        /** true untuk kind grid yang memakai `Browse.q` (genre, negara, atau pencarian), bukan rak. */
        fun isQueryKind(kind: String): Boolean = kind == GENRE || kind == SEARCH || kind == COUNTRY

        /** true untuk Hub, grid rak mana pun, dan grid genre/pencarian (dipakai untuk warna kepala, filter, dan isolasi dari Anime/Donghua). */
        fun isDramaKind(kind: String): Boolean = kind == HUB || isQueryKind(kind) || fromKind(kind) != null
    }
}
