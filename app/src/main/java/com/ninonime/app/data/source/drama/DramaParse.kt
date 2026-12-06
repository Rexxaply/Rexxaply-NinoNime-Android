package com.ninonime.app.data.source.drama

import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimePage
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.SRC_DRAMA
import com.ninonime.app.data.source.ContentDetail
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.stableId

/**
 * Pengurai HTML/JSON sumber drama. Fungsi murni: masukan teks, keluaran model aplikasi; tanpa jaringan dan tanpa API Android.
 *
 * ATURAN KELUARAN (berlaku untuk semua fungsi di sini, supaya UI tidak perlu diubah):
 *  - Setiap [Anime] memakai [card]: `category = DRAMA`, `sourceId = "drama"`, `sourceKey` = path/slug judul di sumber, `id = stableId(...)`.
 *  - `type` = "Series" atau "Movie". Film: `eps = 1` dan tepat SATU [EpInfo] (n = 1) di detail.
 *  - Episode series: `n = EpCode.code(season, nomor)` (S2E5 = 2005), `season`/`no` ikut diisi. Judul tanpa season memakai season 0.
 *  - Kunci episode ([EpInfo.key]) bebas bagi sumber, tetapi harus cukup untuk [DramaFetch.streams] (mis. path halaman tonton).
 */
internal object DramaParse {
    /** Id judul yang stabil dari slug. */
    fun idOf(slug: String): Int = stableId(DramaConfig.ID_OFFSET, slug)

    /** Pembuat item katalog yang memenuhi aturan di atas. [slug] juga menjadi `sourceKey`. */
    fun card(
        slug: String, title: String, cover: String = "", type: String = "Series", year: Int? = null, score: Double? = null,
        genres: List<String> = emptyList(), synopsis: String = "", airing: Boolean = false, eps: Int? = null, duration: String = "",
    ) = Anime(
        id = idOf(slug), title = title, cover = cover, score = score, eps = if (type == "Movie") 1 else eps,
        status = if (airing) "Currently Airing" else "Finished Airing", airing = airing, type = type, year = year,
        duration = duration, genres = genres, synopsis = synopsis,
        category = ContentCategory.DRAMA, sourceId = SRC_DRAMA, sourceKey = slug,
    )

    /** Satu [EpInfo] bersesi: `n` = [EpCode.code]. [aired] ISO ("2025-03-01") atau kosong. */
    fun episode(season: Int, no: Int, title: String, aired: String, key: String) =
        EpInfo(n = EpCode.code(season, no), title = title, aired = aired, filler = false, key = key, season = season, no = no)

    // ------------------------------------------------------------------------------------------------ TODO: isi untuk sumber nyata

    /**
     * Uraikan halaman daftar/hasil cari.
     * @param html isi halaman daftar (kartu judul).
     * @return [AnimePage]: item dibuat dengan [card]; `next` = masih ada halaman berikutnya.
     */
    @Suppress("UNUSED_PARAMETER")
    fun list(html: String): AnimePage = notReady("list")

    /**
     * Uraikan teks mentah satu rak Hub Drama ([DramaFetch.section]).
     * @param shelf rak asal teks; menentukan aturan saring di bawah.
     * @param raw HTML/JSON apa adanya.
     * @return [AnimePage]: kartu dibuat dengan [card] (urutan sumber dipertahankan, judul kembar dibuang); `next` = masih ada halaman berikutnya.
     *
     * Aturan per rak:
     *  - [DramaShelf.TRENDING]      : semua jenis (Series & Movie). Item pertama = paling trend (5 teratas jadi banner).
     *  - [DramaShelf.TOP_JAPAN]     : hanya judul asal Jepang. Tulis "Jepang" di `genres` bila sumber memberi negara (dipakai filter genre).
     *  - [DramaShelf.TOP_KOREA]     : hanya judul asal Korea Selatan; tulis "Korea" di `genres` bila ada.
     *  - [DramaShelf.BOX_MOVIES]    : hanya `type = "Movie"` (buang series bila sumber mencampur).
     *  - [DramaShelf.LATEST_SERIES] : hanya `type = "Series"`; `airing = true` bila masih tayang.
     *  - [DramaShelf.LATEST_MOVIES] : hanya `type = "Movie"`.
     * Kartu tanpa judul/slug dilewati (bukan galat); halaman tanpa kartu sama sekali → `AnimePage(emptyList(), false)`.
     */
    @Suppress("UNUSED_PARAMETER")
    fun section(shelf: DramaShelf, raw: String): AnimePage = notReady("section(${shelf.key})")

    /**
     * Uraikan daftar genre ([DramaFetch.genres]).
     * @param raw teks mentah dari sumber.
     * @return [DramaGenre] urut seperti di sumber, tanpa kembar dan TANPA genre dewasa (`GenreLogic.isAdult`). Kosong = UI memakai daftar bawaan.
     *  `name` harus nama yang juga dikenali [DramaFetch.byGenre] (ubah ke slug sumber di sana bila perlu).
     */
    @Suppress("UNUSED_PARAMETER")
    fun genres(raw: String): List<DramaGenre> = notReady("genres")

    /**
     * Uraikan halaman detail satu judul.
     * @param html isi halaman detail.
     * @param sourceKey kunci judul (sama dengan `Anime.sourceKey`).
     * @return [ContentDetail]: metadata ([card]) + semua episode lintas season lewat [episode]; film = satu episode n = 1.
     */
    @Suppress("UNUSED_PARAMETER")
    fun detail(html: String, sourceKey: String): ContentDetail = notReady("detail")

    /**
     * Uraikan halaman/respons pemutar menjadi daftar stream.
     * @param html isi halaman tonton atau JSON pemutar.
     * @param episodeKey kunci episode ([EpInfo.key]).
     * @return daftar [VideoStream]: alamat langsung (`isEmbed=false`) untuk ExoPlayer, halaman pemutar web (`isEmbed=true`) sebagai cadangan.
     */
    @Suppress("UNUSED_PARAMETER")
    fun streams(html: String, episodeKey: String): List<VideoStream> = notReady("streams")

    private fun notReady(what: String): Nothing = throw com.ninonime.app.data.ApiError("Sumber drama belum dipasang (DramaParse.$what).")
}
