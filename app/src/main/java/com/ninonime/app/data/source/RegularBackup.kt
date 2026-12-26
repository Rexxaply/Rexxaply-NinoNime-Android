package com.ninonime.app.data.source

/**
 * Aturan murni cadangan server lintas-sumber Anime reguler (Samehadaku, Kuronime, NinoNime 3, NinoNime 4, NinoNime 5):
 * pencocokan judul longgar lewat [TitleNorm.matchKey], pemilihan episode, dan urutan stream. Berkas MURNI (dites di jvm-tests).
 */
object RegularBackup {
    /** Kunci judul longgar lintas-server (lihat [TitleNorm.matchKey]). */
    fun matchKey(title: String, type: String = ""): String = TitleNorm.matchKey(title, type)

    /**
     * Kandidat dengan [matchKey] persis sama yang diterima [accept] (mis. menolak artikel Hentong/Hentai NinoNime 5).
     * [accept] hanya dipanggil untuk kandidat yang judulnya sudah cocok.
     */
    suspend fun <T> pickExact(
        title: String, type: String, candidates: List<T>,
        titleOf: (T) -> String, typeOf: (T) -> String,
        accept: suspend (T) -> Boolean = { true },
    ): T? {
        val want = TitleNorm.matchKey(title, type)
        if (want.isEmpty()) return null
        for (c in candidates) {
            if (TitleNorm.matchKey(titleOf(c), typeOf(c)) != want) continue
            if (accept(c)) return c
        }
        return null
    }

    /** Kandidat awalan judul (longgar) yang tunggal setelah disaring [accept]; Movie tidak dipasangkan dengan seri. */
    suspend fun <T> pickCut(
        title: String, type: String, candidates: List<T>,
        titleOf: (T) -> String, typeOf: (T) -> String,
        accept: suspend (T) -> Boolean = { true },
    ): T? {
        val movie = type.trim().equals("movie", true)
        val matched = candidates.filter {
            typeOf(it).trim().equals("movie", true) == movie &&
                (TitleNorm.isCutMatch(title, titleOf(it)) || TitleNorm.isCutMatch(titleOf(it), title))
        }.distinctBy { TitleNorm.matchKey(titleOf(it), typeOf(it)) }
        return matched.filter { accept(it) }.singleOrNull()
    }

    /** [pickExact], lalu [pickCut] bila tidak ada yang persis. */
    suspend fun <T> pickMatch(
        title: String, type: String, candidates: List<T>,
        titleOf: (T) -> String, typeOf: (T) -> String,
        accept: suspend (T) -> Boolean = { true },
    ): T? = pickExact(title, type, candidates, titleOf, typeOf, accept)
        ?: pickCut(title, type, candidates, titleOf, typeOf, accept)

    /** Episode dengan nomor ternormalisasi sama dengan [want] ("01" = "1", "12.50" = "12.5"). */
    fun <T> pickEpisode(want: String, eps: List<T>, noOf: (T) -> String): T? {
        val w = EpisodeMerge.normNumber(want) ?: want.trim()
        return eps.firstOrNull {
            val raw = noOf(it)
            (EpisodeMerge.normNumber(raw) ?: raw.trim()) == w
        }
    }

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
