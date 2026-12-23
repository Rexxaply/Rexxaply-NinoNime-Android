package com.ninonime.desktop.ui.browse

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimePage
import com.ninonime.app.data.Browse
import com.ninonime.app.data.GENRE_LIST
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.data.source.drama.DramaShelf
import com.ninonime.desktop.boot.Boot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Pilihan pengguna di satu halaman "Lihat semua". [genre] hanya untuk Anime, [cat] ("" / "anime" / "donghua") hanya untuk Movie dan Tamat. */
data class BrowseKey(val kind: String, val q: String = "", val sort: String = "new", val genre: String = "", val cat: String = "") {
    internal fun request(): Browse = when {
        genre.isNotEmpty() -> Browse("genre", GENRE_LIST.firstOrNull { it.name == genre }?.id ?: 0, sort)
        kind == "hot" -> Browse("anime", sort = "pop")
        else -> Browse(kind, sort = sort, cat = cat, q = q)
    }
}

object BrowseRules {
    /** Urutan yang benar-benar didukung sumbernya. */
    fun sorts(kind: String): List<Pair<String, String>> = when {
        kind == "hot" || kind == "season" -> emptyList()
        DramaShelf.isDramaKind(kind) -> listOf("new" to "Bawaan", "score" to "Skor", "az" to "A–Z")
        else -> listOf("new" to "Terbaru", "pop" to "Populer", "score" to "Skor", "az" to "A–Z")
    }
    fun genres(kind: String): List<String> = if (kind == "anime") GENRE_LIST.map { it.name } else emptyList()
    fun filtered(kind: String) = sorts(kind).isNotEmpty() || genres(kind).isNotEmpty()
    fun mixed(kind: String) = kind == "movie" || kind == "end"
}

/** Daftar yang dimuat bertahap. [items] null = masih dimuat (atau gagal bila [failed]). */
class BrowseList(private val load: suspend (Int) -> AnimePage) {
    var items by mutableStateOf<List<Anime>?>(null)
    var more by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var failed by mutableStateOf(false)
    private var page = 0

    fun next(): Job? {
        if (loading || page > 0 && !more) return null
        loading = true; failed = false
        return Boot.scope.launch {
            try {
                val r = load(page + 1)
                val old = items.orEmpty()
                val all = (old + r.items).distinctBy { it.id }
                page++; more = r.next && all.size > old.size; items = all
            } catch (e: CancellationException) { throw e } catch (e: Exception) { failed = true } finally { loading = false }
        }
    }
}

/** Diingat supaya kembali dari Info tidak memuat ulang. */
object BrowseModel {
    private val memory = object : LinkedHashMap<BrowseKey, BrowseList>(16, .75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<BrowseKey, BrowseList>?) = size > 16
    }
    fun of(key: BrowseKey): BrowseList = memory.getOrPut(key) { BrowseList { SourceRegistry.browse(key.request(), it) } }
}
