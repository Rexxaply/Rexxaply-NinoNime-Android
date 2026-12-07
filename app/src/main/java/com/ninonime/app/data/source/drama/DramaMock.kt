package com.ninonime.app.data.source.drama

import com.ninonime.app.data.Anime
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.source.ContentDetail

/**
 * Data contoh kategori DRAMA untuk menguji UI tanpa jaringan: series satu season, series multi-season, series tanpa season (daftar lurus),
 * dua film, dan satu judul tanpa sampul. Semua judul rekaan. Dipakai [DramaSource] selama [DramaConfig.BASE_URL] kosong.
 */
internal object DramaMock {
    /** [seasons] = jumlah episode tiap season (S1, S2, …). [flat] > 0 = series tanpa season (daftar lurus, season 0). Film: keduanya kosong. */
    private class T(
        val slug: String, val title: String, val type: String = "Series", val year: Int, val score: Double, val genres: List<String>,
        val synopsis: String, val seasons: List<Int> = emptyList(), val flat: Int = 0, val airing: Boolean = false, val cover: Boolean = true, val minutes: Int = 0,
        /** Negara asal: "id", "jp", "kr". [trend] = peringkat trending (1 = paling trend, 0 = tidak masuk). */
        val country: String = "id", val trend: Int = 0,
    ) {
        val cardCover get() = if (cover) "https://picsum.photos/seed/$slug/400/600" else ""
        val epCount get() = if (type == "Movie") 1 else if (flat > 0) flat else seasons.sum()
    }

    private val titles = listOf(
        T("langit-senja", "Langit Senja", year = 2025, score = 8.4, genres = listOf("Drama", "Romance"), seasons = listOf(16),
            synopsis = "Dua sahabat lama bertemu lagi di kota pelabuhan dan harus memilih antara karier dan rumah."),
        T("mahkota-bayangan", "Mahkota Bayangan", year = 2026, score = 8.9, genres = listOf("Thriller", "Crime", "Drama"), seasons = listOf(10, 10, 8), airing = true,
            synopsis = "Seorang jaksa muda membongkar jaringan yang menguasai kota selama tiga musim penuh intrik."),
        T("kota-di-balik-kabut", "Kota di Balik Kabut", year = 2024, score = 8.1, genres = listOf("Mystery", "Thriller"), seasons = listOf(8, 6),
            synopsis = "Hilangnya seorang guru membuka rahasia lama desa yang selalu diselimuti kabut."),
        T("dapur-nenek-rina", "Dapur Nenek Rina", year = 2026, score = 7.7, genres = listOf("Comedy", "Family"), seasons = listOf(12), airing = true,
            synopsis = "Warung kecil milik seorang nenek jadi tempat berkumpul keluarga besar yang tak pernah akur."),
        T("sepuluh-ribu-langkah", "Sepuluh Ribu Langkah", year = 2023, score = 7.9, genres = listOf("Drama", "Slice of Life"), flat = 24,
            synopsis = "Seorang kurir menyusuri kota yang sama setiap hari dan perlahan mengenal orang-orang di dalamnya."),
        T("surat-untuk-hujan", "Surat untuk Hujan", type = "Movie", year = 2024, score = 8.0, genres = listOf("Romance", "Drama"), minutes = 118,
            synopsis = "Sebuah surat yang terlambat sepuluh tahun mengubah keputusan dua orang yang pernah saling mencintai."),
        T("jejak-terakhir", "Jejak Terakhir", type = "Movie", year = 2023, score = 7.5, genres = listOf("Thriller", "Action"), minutes = 104,
            synopsis = "Mantan pelacak harus menyusuri satu jejak terakhir sebelum badai menutup semua jalan."),
        T("kisah-tanpa-sampul", "Kisah Tanpa Sampul", year = 2022, score = 7.2, genres = listOf("Fantasy", "Drama"), seasons = listOf(6), cover = false, flat = 0,
            synopsis = "Judul contoh tanpa gambar sampul untuk menguji tampilan cadangan."),
        T("musim-sakura-terakhir", "Musim Sakura Terakhir", year = 2026, score = 8.7, genres = listOf("Romance", "Drama"), seasons = listOf(11), airing = true,
            country = "jp", trend = 2, synopsis = "Guru musik di kota kecil Jepang menyiapkan konser terakhir sebelum sekolahnya ditutup."),
        T("detektif-stasiun-tujuh", "Detektif Stasiun Tujuh", year = 2025, score = 8.3, genres = listOf("Mystery", "Crime"), seasons = listOf(10, 10),
            country = "jp", synopsis = "Petugas stasiun kereta memecahkan kasus kecil yang selalu berujung pada satu misteri besar."),
        T("rumah-di-ujung-gang", "Rumah di Ujung Gang", year = 2026, score = 9.0, genres = listOf("Family", "Drama"), seasons = listOf(16), airing = true,
            country = "kr", trend = 1, synopsis = "Empat keluarga di satu gang sempit di Seoul saling menjaga rahasia selama tiga puluh tahun."),
        T("ceo-paruh-waktu", "CEO Paruh Waktu", year = 2025, score = 8.2, genres = listOf("Comedy", "Romance"), seasons = listOf(12, 12),
            country = "kr", trend = 4, synopsis = "Pewaris perusahaan menyamar sebagai pegawai magang di kantornya sendiri."),
        T("pengacara-hujan", "Pengacara Hujan", year = 2024, score = 8.6, genres = listOf("Legal", "Drama"), seasons = listOf(16),
            country = "kr", synopsis = "Pengacara muda hanya menerima perkara yang ditolak semua kantor hukum lain."),
        T("kereta-tengah-malam", "Kereta Tengah Malam", type = "Movie", year = 2026, score = 8.5, genres = listOf("Thriller", "Action"), minutes = 126,
            country = "kr", trend = 3, synopsis = "Penumpang kereta terakhir menyadari salah satu dari mereka tidak pernah membeli tiket."),
        T("bento-untuk-ayah", "Bento untuk Ayah", type = "Movie", year = 2025, score = 7.8, genres = listOf("Family", "Drama"), minutes = 109,
            country = "jp", trend = 5, synopsis = "Seorang anak belajar memasak bento resep almarhum ibunya untuk ayah yang pendiam."),
    )

    private fun card(t: T): Anime = DramaParse.card(
        t.slug, t.title, t.cardCover, t.type, t.year, t.score, t.genres, t.synopsis, t.airing, t.epCount,
        duration = if (t.minutes > 0) "${t.minutes} menit" else "",
    )

    /** Kunci episode contoh: "drama|slug|kode". */
    private fun epKey(slug: String, code: Int) = "drama|$slug|$code"

    private fun episodes(t: T): List<EpInfo> = when {
        t.type == "Movie" -> listOf(DramaParse.episode(0, 1, t.title, "${t.year}-06-01", epKey(t.slug, 1)))
        t.flat > 0 -> (1..t.flat).map { DramaParse.episode(0, it, "Episode $it", "${t.year}-03-%02d".format(1 + (it % 28)), epKey(t.slug, it)) }
        else -> t.seasons.flatMapIndexed { i, count ->
            val s = i + 1
            (1..count).map { e -> DramaParse.episode(s, e, "Episode $e", "${t.year + i}-0${1 + (e % 9)}-%02d".format(1 + (e % 28)), epKey(t.slug, s * 1000 + e)) }
        }
    }

    /** Semua kartu menurut rak: "hot" (skor tertinggi), "latest" (airing dulu), "completed" (bukan airing), "movies". */
    fun shelf(kind: String): List<Anime> = when (kind) {
        "hot" -> titles.sortedByDescending { it.score }
        "latest" -> titles.sortedWith(compareByDescending<T> { it.airing }.thenByDescending { it.year })
        "completed" -> titles.filter { !it.airing && it.type != "Movie" }
        "movies" -> titles.filter { it.type == "Movie" }
        else -> titles
    }.map(::card)

    /**
     * Isi contoh satu rak Hub Drama (mengikuti aturan [DramaParse.section]): Trending urut [T.trend], Top Jepang/Korea urut skor
     * menurut negara, Box Movies = film urut skor, Series/Film Terbaru urut tahun (yang masih tayang dulu).
     */
    fun section(shelf: DramaShelf): List<Anime> = when (shelf) {
        DramaShelf.TRENDING -> titles.filter { it.trend > 0 }.sortedBy { it.trend } + titles.filter { it.trend == 0 }.sortedByDescending { it.score }
        DramaShelf.TOP_JAPAN -> titles.filter { it.country == "jp" && it.type != "Movie" }.sortedByDescending { it.score }
        DramaShelf.TOP_KOREA -> titles.filter { it.country == "kr" && it.type != "Movie" }.sortedByDescending { it.score }
        DramaShelf.BOX_MOVIES -> titles.filter { it.type == "Movie" }.sortedByDescending { it.score }
        DramaShelf.LATEST_SERIES -> titles.filter { it.type != "Movie" }.sortedWith(compareByDescending<T> { it.airing }.thenByDescending { it.year })
        DramaShelf.LATEST_MOVIES -> titles.filter { it.type == "Movie" }.sortedByDescending { it.year }
    }.map(::card)

    fun byGenre(genre: String): List<Anime> = titles.filter { t -> t.genres.any { it.equals(genre, true) } }.map(::card)

    fun byCountry(code: String): List<Anime> = titles.filter { it.country.equals(code.trim(), true) }.map(::card)

    fun search(q: String): List<Anime> = titles.filter { it.title.contains(q, true) || it.genres.any { g -> g.equals(q, true) } }.map(::card)

    fun detail(slug: String): ContentDetail? = titles.firstOrNull { it.slug == slug }?.let { ContentDetail(card(it), episodes(it)) }

    fun page(all: List<Anime>, page: Int): Pair<List<Anime>, Boolean> {
        val from = ((page.coerceAtLeast(1)) - 1) * DramaConfig.MOCK_PAGE
        if (from >= all.size) return emptyList<Anime>() to false
        val to = minOf(all.size, from + DramaConfig.MOCK_PAGE)
        return all.subList(from, to) to (to < all.size)
    }
}
