package com.ninonime.desktop.komik

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.MangaAsk
import com.ninonime.app.data.Supa
import com.ninonime.app.data.komik.KOMIK_SOURCES
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikDetail
import com.ninonime.app.data.komik.KomikError
import com.ninonime.app.data.komik.KomikFilterData
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.komik.KomikPageList
import com.ninonime.app.data.komik.KomikReadMarks
import com.ninonime.app.data.komik.KomikSourceConfig
import com.ninonime.desktop.boot.Boot
import kotlinx.coroutines.launch

enum class ComicTab(val label: String) { HOME("Beranda"), FIND("Jelajah"), SHELF("Koleksi"), PAST("Riwayat") }

/** Saringan di halaman Jelajah. */
data class ComicQuery(val src: String, val q: String = "", val type: String = "", val status: String = "", val sort: String = "update", val genres: List<String> = emptyList())

/** Keadaan Ninokuu selama aplikasi terbuka: sumber, daftar, dan detail yang sudah dimuat. Data dan akunnya sama dengan Mode Baca di HP. */
object Comics {
    private fun prefs() = Supa.prefs()
    val sources get() = KOMIK_SOURCES.filter { it.ready }
    fun sourceName(id: String) = KOMIK_SOURCES.firstOrNull { it.id == id }?.name ?: id
    fun typeName(t: String) = t.replaceFirstChar { it.uppercase() }

    val types = listOf("" to "Semua", "manga" to "Manga", "manhwa" to "Manhwa", "manhua" to "Manhua")
    val statuses = mapOf("" to "Semua status", "ongoing" to "Berjalan", "completed" to "Tamat", "hiatus" to "Hiatus")
    val sorts = mapOf("update" to "New Update", "popular" to "Populer", "rating" to "Rating tertinggi", "az" to "Judul A–Z", "za" to "Judul Z–A")
    /** Urutan yang didukung tiap sumber, sama dengan di HP. */
    fun sortsOf(src: String) = when (src) { "shinigami" -> listOf("update", "popular", "rating"); "westmanga", "bacakomik" -> listOf("update", "popular", "az", "za"); else -> listOf("update", "popular") }

    var tab by mutableStateOf(ComicTab.HOME)
    var query by mutableStateOf(ComicQuery("komiku"))
    private var ready = false
    /** Pilihan kata kunci di atas hasil, hanya selama pencarian dibuka dari halaman anime. */
    var hints by mutableStateOf<List<String>>(emptyList()); private set
    private var before: ComicQuery? = null

    /** Pencarian dari halaman anime. Sumbernya hanya dipinjam: tidak disimpan, dan [settle] mengembalikan yang semula. */
    fun seek(ask: MangaAsk) {
        if (!ready) { ready = true; runCatching { loadSource() } }
        if (before == null) before = query
        val src = ask.source(query.src)
        query = ComicQuery(src, ask.words.firstOrNull().orEmpty(), sort = query.sort.takeIf { it in sortsOf(src) } ?: "update"); hints = ask.words; tab = ComicTab.FIND
    }
    /** Selesai mencari. [back] = pulang ke animenya, jadi sumber dan saringan sebelumnya dipasang lagi. */
    fun settle(back: Boolean) { val q = before ?: return; before = null; hints = emptyList(); if (back) query = q }

    fun loadSource() { val s = prefs().getString("nk_home_src", null)?.takeIf { s -> sources.any { it.id == s } } ?: "komiku"; if (s != query.src) query = query.copy(src = s, genres = emptyList()) }
    fun start() {
        if (!ready) { ready = true; loadSource() }
        Boot.scope.launch { runCatching { KomikSourceConfig.refresh() }; runCatching { KomikLibrary.refresh() }; runCatching { KomikLibrary.refreshLatest() } }
    }

    /** Sumber dipakai bersama Beranda dan Jelajah; genre milik sumber lama tidak berlaku lagi. */
    fun chooseSource(id: String) {
        if (id == query.src) return
        prefs().edit().putString("nk_home_src", id).apply()
        query = query.copy(src = id, genres = emptyList(), status = "", sort = query.sort.takeIf { it in sortsOf(id) } ?: "update")
    }

    // ---- daftar, disimpan supaya berpindah halaman tidak memuat ulang
    private val lists = object : LinkedHashMap<ComicQuery, ComicList>(16, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<ComicQuery, ComicList>?) = size > 20 }
    fun list(q: ComicQuery): ComicList {
        lists[q]?.let { if (!it.stale) return it }
        return (if (q.q.isBlank()) ComicList { p -> KomikApi.browse(q.src, "", q.type, q.status, q.sort, p, 24, q.genres) } else ComicSearch(q).list()).also { lists[q] = it }
    }

    /** Rak tambahan Beranda ([KomikHomeFeed]), menurut kuncinya. */
    private val extras = object : LinkedHashMap<String, ComicList>(16, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, ComicList>?) = size > 24 }
    fun extra(key: String, load: suspend (Int) -> KomikPageList): ComicList = extras[key]?.takeIf { !it.stale } ?: ComicList(load).also { extras[key] = it }

    val filters = mutableStateMapOf<String, KomikFilterData>()
    fun loadFilters(src: String) { if (src !in filters) Boot.scope.launch { runCatching { KomikApi.filters(src) }.onSuccess { filters[src] = it } } }

    // ---- detail
    class Info(val src: String, val id: String, title: String, cover: String) {
        var title by mutableStateOf(title); internal set
        var cover by mutableStateOf(cover); internal set
        var detail by mutableStateOf<KomikDetail?>(null); internal set
        var error by mutableStateOf<String?>(null); internal set
        var similar by mutableStateOf<List<KomikItem>>(emptyList()); internal set
        private var busy = false

        fun load() {
            if (busy || detail != null) return
            busy = true; error = null
            Boot.scope.launch {
                try {
                    val d = full(KomikApi.detail(src, id))
                    if (d.title.isNotBlank()) title = d.title
                    if (d.cover.isNotBlank()) { cover = d.cover; ComicCovers.note(src, id, d.cover) }
                    detail = d; KomikLibrary.noteDetail(d); marks()
                    // serupa: genre pertamanya di sumber yang sama, selain itu yang populer
                    val genre = runCatching { KomikApi.filters(src).genres }.getOrNull().orEmpty().firstOrNull { g -> d.tags.any { it.equals(g.name, true) } }?.id
                    similar = runCatching { KomikApi.browse(src, sort = "popular", limit = 18, genres = listOfNotNull(genre)).items.filter { it.id != id }.take(16) }.getOrDefault(emptyList())
                } catch (e: KomikError) { error = e.message } catch (e: Exception) { error = "Komiknya belum bisa dimuat." } finally { busy = false }
            }
        }

        /** Tanda sudah dibaca dari HP. */
        suspend fun marks() { detail?.let { KomikReadMarks.sync(src, id, it.chapters) } }

        /** Seri panjang dikirim bertahap oleh server; sisanya disambung di sini. */
        private suspend fun full(first: KomikDetail): KomikDetail {
            var d = first; var off = d.moreOffset; var guard = 0
            while (off != null && guard++ < 12) { val (l, next) = runCatching { KomikApi.moreChapters(src, id, off!!) }.getOrNull() ?: break; if (l.isEmpty()) break; d = d.copy(chapters = (d.chapters + l).distinctBy { it.id }, moreOffset = next); off = next }
            return d
        }
    }

    private val infos = object : LinkedHashMap<String, Info>(16, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Info>?) = size > 14 }
    fun info(src: String, id: String, title: String = "", cover: String = "") = infos.getOrPut("$src|$id") { Info(src, id, title, cover) }

    fun clear() { lists.clear(); extras.clear(); infos.clear(); tab = ComicTab.HOME }
}
