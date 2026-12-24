package com.ninonime.desktop.nav

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeAsk
import com.ninonime.app.data.AnimeCache
import com.ninonime.app.data.MangaAsk
import com.ninonime.desktop.komik.ComicTab
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.ui.search.SearchQuery

/** Tumpukan halaman. Menu utama selalu di dasar; Info ditumpuk di atasnya. */
class Navigator {
    var stack by mutableStateOf<List<Route>>(listOf(Route.Home))
        private set
    val current: Route get() = stack.last()
    val tab: Tab get() = Tab.entries.firstOrNull { it.route == stack.first() } ?: Tab.HOME

    /** Bagian aplikasi yang sedang dibuka, satu-satunya yang ditandai di menu samping. Info, pengaturan, dan utas ikut bagian yang membukanya. */
    val place: Route get() = stack.last { r -> r is Route.Browse || r == Route.Leaders || r == Route.Discuss || r == Route.Comics || r == stack.first() }

    val canBack: Boolean get() = stack.size > 1 || stack.first() != Route.Home

    /** Naik tiap kolom cari diminta aktif (Ctrl+K). */
    var searchFocus by mutableIntStateOf(0)
        private set

    fun open(t: Tab) { SearchQuery.settle(); stack = listOf(t.route) }

    fun open(a: Anime) {
        if (a.id == 0) return
        AnimeCache.put(a)
        if ((current as? Route.Detail)?.anime?.id != a.id) push(Route.Detail(a))
    }

    /** Halaman lain yang ditumpuk di atas halaman sekarang (pengaturan). */
    fun go(r: Route) { if (current != r) push(r) }
    /** "Lihat semua" ditumpuk di atas halaman sekarang. */
    fun browse(kind: String, q: String = "") { Route.Browse(kind, q).let { if (current != it) push(it) } }

    /** Pintasan di menu: langsung dari Beranda, supaya Kembali selalu ke sana. */
    fun shortcut(kind: String) { stack = listOf(Route.Home, Route.Browse(kind)) }

    val inComics: Boolean get() = stack.any { it == Route.Comics }
    private var watching = listOf<Route>(Route.Home)
    private var reading = listOf<Route>(Route.Home, Route.Comics)

    /** Pindah antara NinoNime dan Ninokuu; masing-masing kembali ke halaman yang terakhir dibuka. */
    fun swap() { if (inComics) { reading = stack; stack = watching } else { watching = stack; stack = reading } }
    fun comics(tab: ComicTab) { if (!inComics) watching = stack; Comics.settle(back = false); SearchQuery.settle(); Comics.tab = tab; stack = listOf(Route.Home, Route.Comics) }
    fun comic(src: String, id: String, title: String = "", cover: String = "") {
        val now = current
        if (!(now is Route.Comic && now.src == src && now.id == id)) push(Route.Comic(src, id, title, cover))
    }
    /** Dari Info anime ke komiknya, dan sebaliknya. Halaman asalnya diingat supaya tombol di seberang cukup kembali, bukan menumpuk terus. */
    fun read(src: String, id: String, title: String, cover: String) { push(Route.Comic(src, id, title, cover, fromAnime = current is Route.Detail)) }
    fun watch(a: Anime) { if (a.id != 0) { AnimeCache.put(a); push(Route.Detail(a, fromComic = current is Route.Comic)) } }
    /** Pencarian anime dari halaman komik, ditumpuk di atasnya. */
    fun findAnime(ask: AnimeAsk) { SearchQuery.seek(ask); go(Route.Search) }
    /** Naik tiap kali pulang dari anime ke halaman komiknya. */
    var backToComic by mutableIntStateOf(0)
        private set

    /** Pencarian komik ditumpuk di atas halaman sekarang, jadi Kembali pulang ke halaman itu. */
    fun findComic(ask: MangaAsk) {
        if (!inComics) watching = stack
        Comics.seek(ask)
        go(Route.Comics)
    }
    private fun push(r: Route) { stack = (stack + r).let { if (it.size > MAX) it.take(2) + it.takeLast(MAX - 2) else it } }

    /** Tampilan sementara di dalam halaman (memangkas video): Kembali dan Esc menutupnya dulu. */
    var over: (() -> Unit)? = null

    /** true bila ada yang ditutup. */
    fun back(): Boolean {
        over?.let { it(); return true }
        if (!canBack) return false
        val left = current
        if (left == Route.Comics) Comics.settle(back = true)
        if (left == Route.Search) SearchQuery.settle()
        stack = if (stack.size > 1) stack.dropLast(1) else listOf(Route.Home)
        if (current is Route.Comic && (left is Route.Detail || left == Route.Search)) backToComic++
        return true
    }

    /** Pemilik jendela profil yang sedang dibuka; null = tertutup, [ME] = akun ini. */
    var profile by mutableStateOf<String?>(null)

    /** Daftar pintasan papan ketik sedang dibuka. */
    var help by mutableStateOf(false)

    fun search() { if (current != Route.Search) { if (inComics) comics(ComicTab.FIND) else open(Tab.SEARCH) }; searchFocus++ }

    companion object { private const val MAX = 12; const val ME = "" }
}
