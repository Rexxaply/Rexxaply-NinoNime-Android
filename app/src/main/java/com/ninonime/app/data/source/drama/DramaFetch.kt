package com.ninonime.app.data.source.drama

import com.ninonime.app.data.AnimePage
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.source.ContentDetail
import com.ninonime.app.data.source.VideoStream

/**
 * Lapisan jaringan sumber drama (dipanggil [DramaSource] hanya bila [DramaConfig.live]). Semua alamat dibangun dari [DramaConfig.BASE_URL],
 * permintaan lewat `SourceHttp` (DNS-over-HTTPS, timeout aman), lalu hasilnya diserahkan ke [DramaParse]. Semua fungsi `suspend`: jalankan
 * jaringan di `Dispatchers.IO` dan lempar [ApiError] dengan pesan Indonesia yang ramah bila gagal.
 *
 * TODO: isi tiap fungsi di bawah untuk sumber nyata. Kontraknya tetap, jadi UI dan registri tidak perlu diubah.
 */
internal object DramaFetch {
    /**
     * Daftar judul sebuah rak.
     * @param kind "hot" (populer), "latest" (rilis terbaru), "completed" (tamat), atau "movies" (film).
     * @param page nomor halaman mulai 1.
     * @return halaman judul ([DramaParse.card]) dan penanda `next`.
     */
    @Suppress("UNUSED_PARAMETER")
    suspend fun list(kind: String, page: Int): AnimePage = notReady("list")

    /**
     * Mentah satu rak Hub Drama (dan grid "Lihat semua"-nya). Kembalikan teks apa adanya (HTML atau JSON); penguraian di [DramaParse.section].
     * Satu permintaan per panggilan; jangan memuat halaman berikutnya diam-diam (hemat data).
     *
     * Alamat yang diharapkan per rak (sesuaikan dengan sumber, semua dari [DramaConfig.BASE_URL]):
     *  - [DramaShelf.TRENDING]      : daftar populer/trending minggu ini. Hub memakai 5 teratas untuk banner, grid memakai semuanya.
     *  - [DramaShelf.TOP_JAPAN]     : daftar drama negara Jepang, urut skor/rating tertinggi.
     *  - [DramaShelf.TOP_KOREA]     : daftar drama negara Korea Selatan, urut skor/rating tertinggi.
     *  - [DramaShelf.BOX_MOVIES]    : daftar FILM terpopuler/terlaris (hanya film).
     *  - [DramaShelf.LATEST_SERIES] : daftar SERIES urut rilis/update terbaru.
     *  - [DramaShelf.LATEST_MOVIES] : daftar FILM urut rilis terbaru.
     * Bila sumber tak punya halaman khusus untuk satu rak, ambil daftar terdekat (mis. filter negara/jenis) dan biarkan [DramaParse.section]
     * menyaring; jangan mengubah kontrak.
     *
     * @param shelf rak yang diminta.
     * @param page nomor halaman mulai 1.
     * @return teks mentah halaman/respons.
     * @throws com.ninonime.app.data.ApiError pesan Indonesia yang ramah bila jaringan/sumber gagal (UI menyembunyikan rak yang gagal).
     */
    @Suppress("UNUSED_PARAMETER")
    suspend fun section(shelf: DramaShelf, page: Int): String = notReady("section(${shelf.key})")

    /**
     * Mentah daftar genre untuk "Genre Pilihan" di Hub Drama. Satu permintaan; hasilnya di-cache selama sesi oleh UI.
     * @return teks mentah halaman/respons yang memuat genre (mis. menu genre di beranda sumber); penguraian di [DramaParse.genres].
     * @throws com.ninonime.app.data.ApiError bila gagal; [DramaSource.genres] lalu memakai daftar bawaan `GenreLogic.DRAMA`.
     */
    suspend fun genres(): String = notReady("genres")

    /**
     * Daftar per genre.
     * @param genre nama genre tampil (mis. "Drama", "Thriller"); ubah ke slug sumber bila perlu.
     * @param page nomor halaman mulai 1.
     */
    @Suppress("UNUSED_PARAMETER")
    suspend fun byGenre(genre: String, page: Int): AnimePage = notReady("byGenre")

    /**
     * Pencarian judul.
     * @param query kata kunci (sudah di-trim, tidak kosong).
     * @param page nomor halaman mulai 1.
     */
    @Suppress("UNUSED_PARAMETER")
    suspend fun search(query: String, page: Int): AnimePage = notReady("search")

    /**
     * Metadata + semua episode (lintas season) satu judul.
     * @param sourceKey kunci judul di sumber (`Anime.sourceKey`).
     * @return [ContentDetail]; film = tepat satu episode n = 1.
     */
    @Suppress("UNUSED_PARAMETER")
    suspend fun detail(sourceKey: String): ContentDetail = notReady("detail")

    /**
     * Stream satu episode.
     * @param episodeKey kunci episode (`EpInfo.key`, atau kunci bentukan [com.ninonime.app.data.source.SourceRegistry.episodeKey]).
     * @return daftar [VideoStream]; kosong bila tidak ada (pemanggil menampilkan pesan).
     */
    @Suppress("UNUSED_PARAMETER")
    suspend fun streams(episodeKey: String): List<VideoStream> = notReady("streams")

    private fun notReady(what: String): Nothing = throw ApiError("Sumber drama belum dipasang (DramaFetch.$what).")
}
