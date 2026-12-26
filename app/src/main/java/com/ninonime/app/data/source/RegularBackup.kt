package com.ninonime.app.data.source

/**
 * Aturan murni cadangan server lintas-sumber Anime reguler (Samehadaku, Kuronime, NinoNime 3, NinoNime 4, NinoNime 5):
 * pencocokan judul longgar lewat [TitleNorm.matchKey], pemilihan episode, dan urutan stream. Berkas MURNI (dites di jvm-tests).
 */
object RegularBackup {
    /** Kunci judul longgar lintas-server (lihat [TitleNorm.matchKey]). */
    fun matchKey(title: String, type: String = ""): String = TitleNorm.matchKey(title, type)

    /** Judul/tipe BD hanya boleh dipasangkan dengan entri BD; versi TV tidak ikut teragregasi. */
    fun bdCompatible(wantTitle: String, wantType: String, candTitle: String, candType: String): Boolean =
        !TitleNorm.matchesType("BD", wantType, wantTitle) || TitleNorm.matchesType("BD", candType, candTitle)

    /** Benar bila [a] dan [b] menunjuk episode yang sama (nomor ternormalisasi atau kunci OVA/Special). */
    fun sameEpisode(a: String, b: String): Boolean {
        val na = EpisodeMerge.normNumber(a)
        val nb = EpisodeMerge.normNumber(b)
        if (na != null || nb != null) return na != null && na == nb
        val sa = EpisodeMerge.specialKey(a)
        val sb = EpisodeMerge.specialKey(b)
        if (sa != null || sb != null) return sa != null && sa == sb
        return a.trim().equals(b.trim(), true)
    }

    /**
     * Kandidat dengan [matchKey] persis sama yang diterima [accept] (mis. menolak artikel Hentong/Hentai NinoNime 5).
     * Untuk target BD, kandidat yang kartunya tidak menyebut BD masih diterima bila [bdCheck] (mis. halaman detail)
     * membuktikan rilis BD. [accept] hanya dipanggil untuk kandidat yang judulnya sudah cocok.
     */
    suspend fun <T> pickExact(
        title: String, type: String, candidates: List<T>,
        titleOf: (T) -> String, typeOf: (T) -> String,
        bdCheck: (suspend (T) -> Boolean)? = null,
        accept: suspend (T) -> Boolean = { true },
    ): T? {
        val want = TitleNorm.matchKey(title, type)
        if (want.isEmpty()) return null
        for (c in candidates) {
            if (TitleNorm.matchKey(titleOf(c), typeOf(c)) != want) continue
            if (!bdCompatible(title, type, titleOf(c), typeOf(c)) && bdCheck?.invoke(c) != true) continue
            if (accept(c)) return c
        }
        return null
    }

    /** Kandidat awalan judul (longgar) yang tunggal setelah disaring [accept]; Movie tidak dipasangkan dengan seri. */
    suspend fun <T> pickCut(
        title: String, type: String, candidates: List<T>,
        titleOf: (T) -> String, typeOf: (T) -> String,
        bdCheck: (suspend (T) -> Boolean)? = null,
        accept: suspend (T) -> Boolean = { true },
    ): T? {
        val movie = type.trim().equals("movie", true)
        val matched = candidates.filter {
            typeOf(it).trim().equals("movie", true) == movie &&
                (TitleNorm.isCutMatch(title, titleOf(it)) || TitleNorm.isCutMatch(titleOf(it), title))
        }.distinctBy { TitleNorm.matchKey(titleOf(it), typeOf(it)) }
        val bdOk = matched.filter {
            bdCompatible(title, type, titleOf(it), typeOf(it)) || bdCheck?.invoke(it) == true
        }
        return bdOk.filter { accept(it) }.singleOrNull()
    }

    /** [pickExact], lalu [pickCut] bila tidak ada yang persis. */
    suspend fun <T> pickMatch(
        title: String, type: String, candidates: List<T>,
        titleOf: (T) -> String, typeOf: (T) -> String,
        bdCheck: (suspend (T) -> Boolean)? = null,
        accept: suspend (T) -> Boolean = { true },
    ): T? = pickExact(title, type, candidates, titleOf, typeOf, bdCheck, accept)
        ?: pickCut(title, type, candidates, titleOf, typeOf, bdCheck, accept)

    /** Episode dengan nomor ternormalisasi sama dengan [want] ("01" = "1", "12.50" = "12.5"), atau OVA/Special yang sama. */
    fun <T> pickEpisode(want: String, eps: List<T>, noOf: (T) -> String): T? =
        eps.firstOrNull { sameEpisode(want, noOf(it)) }

    /**
     * Urutan stream gabungan: untuk sumber utama Samehadaku, NinoNime VIP didahulukan, lalu stream utama, lalu cadangan;
     * untuk sumber utama lain, stream utama didahulukan. Pemanggil tetap mengurutkan direct sebelum embed sesudahnya.
     */
    fun <T> orderStreams(
        primaryIsSamehadaku: Boolean, primary: List<T>, backups: List<T>,
        serverNameOf: (T) -> String, vipServerName: String,
    ): List<T> = if (primaryIsSamehadaku) {
        val (vip, rest) = backups.partition { serverNameOf(it) == vipServerName }
        vip + primary + rest
    } else primary + backups
}
