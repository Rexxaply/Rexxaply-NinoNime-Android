package com.ninonime.app.data.komik

import com.ninonime.app.data.GenreArt

/** Isi rak tambahan Beranda Ninokuu, dipakai HP dan PC (bersama.txt). Tidak menyimpan apa pun; yang menyimpannya layar masing-masing. */
object KomikHomeFeed {
    private const val PAGES = 3

    /** Daftar populer yang cukup panjang untuk dibagi [KomikPicks]. Halaman lanjutan yang gagal dilewati. */
    suspend fun pool(src: String): KomikPageList {
        val all = ArrayList<KomikItem>()
        for (p in 1..PAGES) {
            val r = try { KomikApi.browse(src, sort = "popular", page = p, limit = 24) } catch (e: KomikError) { if (p == 1) throw e; break }
            all += r.items
            if (!r.hasNext) break
        }
        return KomikPageList(all.distinctBy { it.id }, false)
    }

    /** Yang sudah tamat, terpopuler dulu. */
    suspend fun done(src: String, page: Int = 1): KomikPageList = KomikApi.browse(src, status = "completed", sort = "popular", page = page, limit = 15)

    suspend fun genres(src: String): List<String> = KomikApi.filters(src).genres.map { it.name }
    suspend fun genre(src: String, name: String, page: Int = 1): KomikPageList {
        val id = GenreArt.find(KomikApi.filters(src).genres, name) { it.name }?.id ?: return KomikPageList(emptyList(), false)
        return KomikApi.browse(src, sort = "popular", page = page, limit = 15, genres = listOf(id))
    }

    /** Yang mirip satu komik: dua genre pertamanya sekaligus, atau satu saja bila hasilnya terlalu sedikit. */
    suspend fun similar(src: String, id: String): KomikPageList {
        val tags = KomikFilters.shown(KomikApi.detail(src, id).tags); val have = KomikApi.filters(src).genres
        val ids = tags.mapNotNull { t -> GenreArt.find(have, t) { it.name }?.id }.distinct().take(2)
        if (ids.isEmpty()) return KomikPageList(emptyList(), false)
        suspend fun ask(g: List<String>) = KomikApi.browse(src, sort = "popular", limit = 24, genres = g).items.filter { it.id != id }
        val both = if (ids.size == 2) ask(ids) else emptyList()
        return KomikPageList(if (both.size >= 6) both else (both + ask(ids.take(1))).distinctBy { it.id }, false)
    }
}
