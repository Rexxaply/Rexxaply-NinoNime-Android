package com.ninonime.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.Browse
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.GachaEmpty
import com.ninonime.app.data.GachaLogic
import com.ninonime.app.data.HomeStore
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.data.fmtScore
import com.ninonime.app.data.source.GenreLogic
import com.ninonime.app.data.source.MetadataCache
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.data.source.drama.DramaShelf
import com.ninonime.app.ui.common.GachaCard
import com.ninonime.app.ui.common.GachaFace
import com.ninonime.app.ui.common.GachaState
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.cover.PosterImage
import com.ninonime.app.ui.cover.uprightCover
import com.ninonime.app.ui.player.PlayerHost
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.random.Random

private val animeGacha = GachaState<Anime>()
private val dramaGacha = GachaState<Anime>()

/** 18+ tidak pernah ikut diundi. */
private fun fits(a: Anime) = a.title.isNotBlank() && a.cover.isNotBlank() && a.category != ContentCategory.MATURE && a.genres.none(GenreLogic::isAdult)

/** Judul yang sudah ada di rak Beranda: nama yang lewat selagi mengacak, dan cadangan bila katalognya tidak terjangkau. */
private fun homePool(): List<Anime> =
    (HomeStore.hot.orEmpty() + HomeStore.season.toList() + HomeStore.donghuaSeason.orEmpty() + listOf("anime", "donghua", "end", "movie").flatMap { HomeStore.shelf[it].orEmpty() })
        .filter { fits(it) && it.category != ContentCategory.DRAMA }.distinctBy { it.id }

private fun dramaPool(): List<Anime> = DramaHubStore.shelves.values.flatten().filter(::fits).distinctBy { it.id }

/** Batas waktu di dalam sumbernya juga berupa pembatalan; diteruskan hanya bila pengundiannya sendiri yang dibatalkan. */
private suspend fun <T> quiet(block: suspend () -> T): T? = try { block() } catch (e: CancellationException) { currentCoroutineContext().ensureActive(); null } catch (_: Exception) { null }

/**
 * Satu judul dari halaman katalog [pages] beserta rating dan sinopsisnya. Judul yang halamannya sudah hilang dilewati. Dengan genre [want], halaman
 * berikutnya ikut dibaca selama pilihannya masih sedikit. [check] = sumbernya tidak menjamin genrenya, jadi dicocokkan lagi di kartu dan di halaman judulnya.
 */
private suspend fun drawFrom(pages: List<suspend () -> List<Anime>>, home: List<Anime>, recent: List<String>, want: List<String>, check: Boolean): Anime? {
    WatchHistory.ensure()
    fun sure(a: Anime) = !check || GachaLogic.matches(a.genres, want)
    var page = emptyList<Anime>(); var answered = false
    withTimeoutOrNull(if (want.isEmpty()) 4_000L else 11_000L) {
        for (load in if (want.isEmpty()) pages.take(1) else pages) {
            val got = quiet(load) ?: continue
            answered = true; page = (page + got.filter { fits(it) && (it.genres.isEmpty() || sure(it)) }).distinctBy { it.id }
            if (page.size >= 5) break
        }
    }
    val pool = (if (page.size >= 5) page else page + home.filter { want.isEmpty() || GachaLogic.matches(it.genres, want) }).distinctBy { it.id }
    val none = GachaEmpty("Belum ada judul yang cocok dengan genre pilihanmu. Coba genre lain.")
    if (pool.isEmpty() && answered && want.isNotEmpty()) throw none
    val seen = WatchHistory.entries.mapTo(HashSet()) { "${it.animeId}" }
    val tried = ArrayList<String>()
    var spare: Anime? = null; var wrong = false
    repeat(4) {
        val a = GachaLogic.pick(pool.filter { "${it.id}" !in tried }, { "${it.id}" }, recent, seen) { Random.nextInt(it) } ?: return@repeat
        tried += "${a.id}"
        var missing = false
        val full = withTimeoutOrNull(3_000) { try { SourceRegistry.info(a.id, a.category, a.sourceId, a.sourceKey) } catch (e: CancellationException) { currentCoroutineContext().ensureActive(); null } catch (_: Exception) { missing = true; null } }
        if (full != null && !sure(a) && !sure(full)) { wrong = true; return@repeat }
        if (full != null && fits(full.copy(category = a.category, cover = full.cover.ifBlank { a.cover }))) return MetadataCache.hydrate(listOf(a)).first()
        // sumbernya lambat: judulnya tetap sah, hanya keterangannya belum lengkap
        if (full == null && !missing && spare == null && sure(a)) spare = MetadataCache.hydrate(listOf(a)).first()
    }
    if (spare == null && wrong) throw none
    return spare
}

private suspend fun drawAnime(recent: List<String>, want: List<String>): Anime? {
    val kinds = GachaLogic.watchKinds(want).ifEmpty { throw GachaEmpty("Kedua genre itu belum bisa digabung. Coba ganti salah satunya.") }
    // donghua keluar kira-kira sekali dari empat kali, kecuali genrenya hanya ada di sana
    val first = kinds.firstOrNull { it.first == (Random.nextInt(4) == 0) } ?: kinds.first()
    val sort = if (Random.nextBoolean()) "popular" else "latest"
    fun page(k: Pair<Boolean, List<String>>, n: Int): suspend () -> List<Anime> = {
        val cat = if (k.first) ContentCategory.DONGHUA else ContentCategory.ANIME
        SourceRegistry.searchGenres(cat, "", "", "", sort, k.second, n).items
    }
    val far = when (want.size) { 0 -> 12; 1 -> 6; else -> 2 }
    return drawFrom(GachaLogic.pages(far) { Random.nextInt(it) }.map { page(first, it) } + (kinds - first).map { page(it, 1) }, homePool(), recent, want, check = false)
}

private suspend fun drawDrama(recent: List<String>, want: List<String>): Anime? {
    val pages = if (want.isEmpty()) listOf(suspend { SourceRegistry.dramaShelf(DramaShelf.values().random(), Random.nextInt(1, 6)).items })
    else GachaLogic.pages(if (want.size == 1) 5 else 3) { Random.nextInt(it) }.flatMap { n -> want.shuffled().map { g -> suspend { SourceRegistry.browse(Browse(DramaShelf.GENRE, q = g), n).items } } }
    return drawFrom(pages, dramaPool(), recent, want, check = want.isNotEmpty())
}

@Composable
internal fun AnimeGacha() = Column(Modifier.padding(top = 26.dp)) {
    Text("Gacha Anime", style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp, lineHeight = 28.sp), modifier = Modifier.padding(bottom = 12.dp))
    WatchGacha(animeGacha, ::homePool, "Genre anime", { GachaLogic.watchGenres() }) { recent, want -> drawAnime(recent, want) }
}

/** Gacha di halaman Drama & Film: seri dan film dari rak dan genre yang sama dengan halamannya. */
@Composable
internal fun DramaGacha(modifier: Modifier) = Column(modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp)) {
    Text("Gacha Drama & Film", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, modifier = Modifier.padding(bottom = 12.dp))
    WatchGacha(dramaGacha, ::dramaPool, "Genre drama & film", { (DramaHubStore.genres?.ifEmpty { null } ?: SourceRegistry.dramaGenres()).map { it.name to it.name } }) { recent, want -> drawDrama(recent, want) }
}

@Composable
private fun WatchGacha(state: GachaState<Anime>, pool: () -> List<Anime>, genreTitle: String, genres: suspend () -> List<Pair<String, String>>, draw: suspend (List<String>, List<String>) -> Anime?) {
    val open = LocalOpenAnime.current
    GachaCard(
        state, "Bingung mau nonton apa? Acak kartunya, nanti dipilihkan satu.", "Tonton", "play",
        keyOf = { "${it.id}" },
        faceOf = { a ->
            val kind = when { a.category == ContentCategory.DONGHUA -> "Donghua"; a.category == ContentCategory.DRAMA && a.type.equals("Movie", true) -> "Film"; else -> a.type }
            GachaFace(
                a.title, fmtScore(a.score),
                listOfNotNull(kind.ifEmpty { null }, a.year?.takeIf { it > 0 }?.toString(), a.genres.take(3).joinToString(", ").ifEmpty { null }).joinToString(" · "),
                a.synopsis.trim(),
            )
        },
        pool = pool, draw = draw, genreTitle = genreTitle, genres = genres,
        art = { a, m -> PosterImage(uprightCover(a), a.title, m) },
        onOpen = { open(it, "gacha") }, onPlay = { PlayerHost.openFirst(it) },
    )
}
