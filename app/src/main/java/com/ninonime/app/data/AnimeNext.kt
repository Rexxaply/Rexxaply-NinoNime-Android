package com.ninonime.app.data

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.komik.KOMIK_SOURCES
import com.ninonime.app.data.source.SourceRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray

/** Bekal halaman pencarian NinoNime bila animenya tidak ditemukan di sumber. */
data class AnimeAsk(val words: List<String>, val category: ContentCategory)

/**
 * Tombol "Tonton Animenya" di satu halaman komik (HP dan PC). AniList ditanya setelah halamannya tampil dan apa pun yang gagal hanya membuat
 * tombolnya tidak muncul; sumber NinoNime baru dicari saat tombolnya diketuk. Komik 18+ tidak pernah ditanyakan.
 */
@Stable
class AnimeNext {
    private var goal by mutableStateOf<Adaptation?>(null)
    private var seen by mutableStateOf<WatchEntry?>(null)
    /** Pengganti tombol bila animenya belum tayang. */
    var soon by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf(false); private set
    val ready: Boolean get() = goal != null

    val label: String get() {
        val g = goal; val e = seen
        return when { g == null || e == null -> "Tonton Animenya"; g.movie -> "Lanjut nonton filmnya"; g.season > 1 -> "Lanjut nonton · Season ${g.season} ep ${e.episode}"; else -> "Lanjut nonton ep ${e.episode}" }
    }

    suspend fun load(src: String, title: String) {
        if (title.isBlank() || KOMIK_SOURCES.none { it.id == src }) return
        val l = AnimeShelf.of(title) ?: run { delay(600); fetch(title) } ?: return
        if (l.isEmpty()) return
        WatchHistory.ensure(); val past = WatchHistory.entries.filter { it.category == ContentCategory.ANIME || it.category == ContentCategory.DONGHUA }
        val last = withContext(Dispatchers.Default) { AnimeNextLogic.watched(l, past) { it.title } }
        seen = last?.second; goal = last?.first ?: AnimeNextLogic.first(l); soon = AnimeNextLogic.soon(l)
    }

    /** null = AniList sedang tidak menjawab; dicoba lagi saat halamannya dibuka berikutnya. */
    private suspend fun fetch(title: String): List<Adaptation>? {
        for (q in AnimeNextLogic.queries(title)) {
            val root = AnimeExtras.comicSearch(q) ?: return null
            val l = withContext(Dispatchers.Default) { AnimeNextLogic.parse(root, title) } ?: continue
            return l.also { AnimeShelf.keep(title, it) }
        }
        return emptyList<Adaptation>().also { AnimeShelf.keep(title, it) }
    }

    /** Tombol diketuk: anime yang dibuka, atau null bila tidak ada di sumber (dibuka pencarian dengan [ask]). */
    suspend fun open(): Anime? {
        seen?.let { return it.anime }
        val g = goal ?: return null
        busy = true
        return try { AnimePlace.of(g) } finally { busy = false }
    }

    fun ask(): AnimeAsk = goal?.let(AnimePlace::ask) ?: AnimeAsk(emptyList(), ContentCategory.ANIME)
}

/** Mencari satu anime AniList di sumber NinoNime. */
object AnimePlace {
    /** Kata kunci halaman pencarian bila [of] tidak menemukannya. */
    fun ask(g: Adaptation): AnimeAsk = AnimeAsk(MangaMatch.words(g.titles).all, if (g.china) ContentCategory.DONGHUA else ContentCategory.ANIME)

    /** Anime ini di riwayat tontonan, langsung dari sumber yang dipakai menontonnya. */
    suspend fun seen(g: Adaptation): Anime? {
        WatchHistory.ensure(); val past = WatchHistory.entries.filter { it.category == ContentCategory.ANIME || it.category == ContentCategory.DONGHUA }
        return withContext(Dispatchers.Default) { AnimeNextLogic.watched(listOf(g), past) { it.title } }?.second?.anime
    }

    /** null = tidak ada di sumber mana pun, atau pencariannya melebihi 25 detik. */
    suspend fun of(g: Adaptation): Anime? {
        AnimeShelf.place(g.id)?.let { return it }
        if (AnimeShelf.absent(g.id)) return null
        return try { withTimeoutOrNull(25_000) { find(g) }?.also { AnimeShelf.keep(g.id, it) } } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
    }

    private suspend fun find(g: Adaptation): Anime? {
        val maybe = LinkedHashMap<Int, Anime>(); val w = MangaMatch.words(g.titles); var failed = false
        for (cat in if (g.china) listOf(ContentCategory.DONGHUA, ContentCategory.ANIME) else listOf(ContentCategory.ANIME)) for (q in listOf(w.long, w.short, w.other).filter { it.isNotEmpty() }.distinctBy { it.lowercase() }) {
            val items = try { withTimeoutOrNull(9_000) { SourceRegistry.searchIn(cat, MangaMatch.plain(q), "", 1).items } } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            if (items == null) { failed = true; continue }
            for (a in items) when (AnimeNextLogic.same(g, a.title, a.alt, a.type)) { AnimeNextLogic.EXACT -> return a; AnimeNextLogic.LOOSE -> maybe.putIfAbsent(a.id, a) }
        }
        // judul yang dipotong sumbernya hanya dibuka bila AniList mengenalinya sebagai anime yang sama
        for (a in maybe.values.take(3)) {
            val m = try { withTimeoutOrNull(6_000) { AnimeExtras.matchOf(a) } } catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true; null }
            if (m?.anilistId == g.id) return a
        }
        if (!failed) AnimeShelf.miss(g.id)
        return null
    }
}

/** Anime tiap komik (7 hari; 1 hari bila tidak ada) dan letaknya di sumber NinoNime. */
private object AnimeShelf {
    private val some = Notes("nn_anime_of", 7 * 86_400_000L, 80)
    private val none = Notes("nn_anime_absent", 86_400_000L)
    private val places = Notes("nn_anime_place", 7 * 86_400_000L)
    private val rest = HashMap<Int, Long>()

    /** Judul yang sama di sumber lain memakai catatan yang sama. */
    private fun key(title: String) = MangaMatch.letters(title)
    fun of(title: String): List<Adaptation>? = some.get(key(title))?.firstOrNull()?.let { t -> runCatching { AnimeNextLogic.decode(Supa.json.parseToJsonElement(t) as JsonArray) }.getOrNull() }
        ?: if (none.get(key(title)) != null) emptyList() else null
    fun keep(title: String, l: List<Adaptation>) { if (l.isEmpty()) none.put(key(title), "") else some.put(key(title), AnimeNextLogic.encode(l)) }

    fun place(id: Int): Anime? = places.get("$id")?.takeIf { it.size >= 6 }?.let { r ->
        val n = r[0].toIntOrNull() ?: return null
        AnimeCache.get(n) ?: Anime(id = n, title = r[1], cover = r[2], category = runCatching { ContentCategory.valueOf(r[3]) }.getOrDefault(ContentCategory.ANIME), sourceId = r[4], sourceKey = r[5])
    }
    fun keep(id: Int, a: Anime) = places.put("$id", "${a.id}", a.title, a.cover, a.category.name, a.sourceId, a.sourceKey)
    /** Baru saja dicari di semua sumber dan tidak ada: ketukan berikutnya langsung ke pencarian. */
    fun absent(id: Int) = synchronized(rest) { System.currentTimeMillis() - (rest[id] ?: 0L) < 600_000L }
    fun miss(id: Int) { synchronized(rest) { rest[id] = System.currentTimeMillis() } }
}
