package com.ninonime.app.data

/**
 * Logika murni (tanpa API Android) untuk episode multi-season kategori DRAMA. Dipisah supaya bisa diuji di JVM (modul jvm-tests).
 *
 * KODE EPISODE ([EpCode.code]): season × 1000 + nomor-dalam-season. S1E5 = 1005, S2E5 = 2005. Film / judul tanpa season memakai nomor biasa
 * (season 0, mis. 1). Kode ini disimpan apa adanya di `EpInfo.n`, `WatchEntry.episode`, `eps_done`, unduhan, komentar dan SQL, jadi tidak ada
 * tipe data yang berubah dan kode tetap stabil walau sumber menyisipkan episode di tengah daftar.
 * Batas: season 1..99, nomor 1..999 → kode maksimum 99_999, muat di batas SQL `nn_resume_push` (100000) dan `SyncRules.capEps` (99_999).
 *
 * PENTING: Anime/Donghua memakai nomor biasa yang bisa ≥ 1000 (mis. One Piece 1180). Karena itu penguraian kode HANYA berlaku untuk kategori
 * DRAMA; selalu tampilkan lewat [EpCode.label]/[EpCode.short] dengan kategorinya, jangan memanggil [EpCode.season] pada kategori lain.
 */
object EpCode {
    const val DRAMA = "DRAMA"
    const val MAX_SEASON = 99
    const val MAX_NO = 999

    /** Kode episode untuk [season] (0 = tanpa season) dan [no] (nomor dalam season). Di luar batas dipaksa masuk rentang. */
    fun code(season: Int, no: Int): Int {
        val n = no.coerceIn(0, MAX_NO)
        return if (season <= 0) n else season.coerceAtMost(MAX_SEASON) * 1000 + n
    }

    /** Season dari kode (0 = tanpa season). Hanya bermakna untuk kategori DRAMA. */
    fun season(code: Int): Int = if (code < 1000) 0 else (code / 1000).coerceAtMost(MAX_SEASON)

    /** Nomor dalam season dari kode. Hanya bermakna untuk kategori DRAMA. */
    fun no(code: Int): Int = if (code < 1000) code else code % 1000

    /** Label lengkap: Anime/Donghua/18+ → "Episode 5"; DRAMA bersesi → "S2 · E5"; DRAMA tanpa season → "Episode 5". */
    fun label(categoryName: String, n: Int): String =
        if (categoryName == DRAMA && season(n) > 0) "S${season(n)} · E${no(n)}" else "Episode ${if (categoryName == DRAMA) no(n) else n}"

    /** Label pendek untuk teks sempit: non-DRAMA → "5"; DRAMA bersesi → "S2 · E5"; DRAMA tanpa season → "5". */
    fun short(categoryName: String, n: Int): String =
        if (categoryName == DRAMA && season(n) > 0) "S${season(n)} · E${no(n)}" else (if (categoryName == DRAMA) no(n) else n).toString()

    /** Label "Eps …" untuk kartu dan teks singkat: non-DRAMA → "Eps 5"; DRAMA bersesi → "S2 · E5"; DRAMA tanpa season → "Eps 5". */
    fun eps(categoryName: String, n: Int): String =
        if (categoryName == DRAMA && season(n) > 0) "S${season(n)} · E${no(n)}" else "Eps ${short(categoryName, n)}"

    /** Label bentuk "Ep …" untuk bilah sempit: non-DRAMA → "Ep 5"; DRAMA bersesi → "S2 · E5"; DRAMA tanpa season → "Ep 5". */
    fun ep(categoryName: String, n: Int): String =
        if (categoryName == DRAMA && season(n) > 0) "S${season(n)} · E${no(n)}" else "Ep ${short(categoryName, n)}"

    /** Penanda untuk nama berkas (tanpa spasi/titik tengah): DRAMA bersesi → "S2E05"; selain itu "Eps5"/"Eps05" ala [prefix]. */
    fun fileTag(categoryName: String, n: Int): String =
        if (categoryName == DRAMA && season(n) > 0) "S${season(n)}E${no(n).toString().padStart(2, '0')}" else "Eps${short(categoryName, n)}"

    /**
     * Label ketika KATEGORI belum diketahui (komentar profil tanpa data judul): kode ≥ 1000 dibaca sebagai kode season+episode ("S1 · E1"),
     * sisanya "Episode N". Bila kategori diketahui, pakai [label] — Anime panjang (mis. 1180) tidak boleh diurai sebagai season.
     */
    fun labelAuto(categoryName: String?, n: Int): String = when {
        !categoryName.isNullOrBlank() -> label(categoryName, n)
        n >= 1000 -> "S${season(n)} · E${no(n)}"
        else -> "Episode $n"
    }

    /** Isi sel kotak episode: nomor dalam season untuk DRAMA (season sudah ditunjukkan chip), nomor biasa untuk lainnya. */
    fun cell(categoryName: String, n: Int): String = (if (categoryName == DRAMA) no(n) else n).toString()

    // Versi yang menerima kategori langsung: `EpCode.label(a.category, n)`
    fun label(category: ContentCategory, n: Int): String = label(category.name, n)
    fun short(category: ContentCategory, n: Int): String = short(category.name, n)
    fun eps(category: ContentCategory, n: Int): String = eps(category.name, n)
    fun ep(category: ContentCategory, n: Int): String = ep(category.name, n)
    fun cell(category: ContentCategory, n: Int): String = cell(category.name, n)
}

/** Satu kelompok season: [season] 0 = tanpa season; [nums] = kode episode terurut naik. */
data class SeasonGroup(val season: Int, val nums: List<Int>)

object SeasonLogic {
    /** Kelompokkan kode episode DRAMA per season (terurut naik; kode ganda dibuang, kode ≤ 0 diabaikan). */
    fun group(codes: Collection<Int>): List<SeasonGroup> =
        codes.filter { it > 0 }.distinct().sorted().groupBy { EpCode.season(it) }
            .map { (s, l) -> SeasonGroup(s, l) }.sortedBy { it.season }

    /** true = tidak perlu chip season (satu kelompok atau kosong): daftar lurus seperti Anime/Donghua. */
    fun isFlat(groups: List<SeasonGroup>): Boolean = groups.size <= 1

    /**
     * Season yang dibuka pertama kali: season episode yang terakhir ditonton ([lastWatched], bila ada di daftar);
     * tanpa riwayat → season pertama. Selalu mengembalikan season yang ada di [groups] (atau 0 bila kosong).
     */
    fun initialSeason(groups: List<SeasonGroup>, lastWatched: Int?): Int {
        if (groups.isEmpty()) return 0
        val s = lastWatched?.takeIf { it > 0 }?.let { EpCode.season(it) }
        return if (s != null && groups.any { it.season == s }) s else groups.first().season
    }

    /**
     * Episode yang dibuka tombol Tonton di banner: yang terakhir ditonton ([lastWatched]) bila masih ada di daftar, selain itu yang paling awal.
     * null = daftarnya kosong.
     */
    fun start(codes: Collection<Int>, lastWatched: Int?): Int? = lastWatched?.takeIf { it in codes } ?: codes.minOrNull()

    /** Episode berikutnya yang sebaiknya diputar setelah [current] pada daftar [codes] (null bila sudah yang terakhir / tidak ada). */
    fun nextAfter(codes: Collection<Int>, current: Int): Int? = codes.filter { it > current }.minOrNull()

    /** Judul tampil chip: "Season 2", atau "Film" bila season 0 bercampur dengan season lain. */
    fun chipLabel(season: Int): String = if (season <= 0) "Lainnya" else "Season $season"

    /** Film = satu item putar, tanpa daftar episode: [type] "Movie" dan paling banyak satu episode. */
    fun isSingle(type: String, episodeCount: Int): Boolean = type.equals("Movie", true) && episodeCount <= 1
}
