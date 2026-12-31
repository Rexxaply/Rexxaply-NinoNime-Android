package com.ninonime.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.GachaLogic
import com.ninonime.app.data.HomeStore
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.data.fmtScore
import com.ninonime.app.data.source.GenreLogic
import com.ninonime.app.data.source.MetadataCache
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.ui.common.GachaCard
import com.ninonime.app.ui.common.GachaFace
import com.ninonime.app.ui.common.GachaState
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.cover.PosterImage
import com.ninonime.app.ui.cover.uprightCover
import com.ninonime.app.ui.player.PlayerHost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.random.Random

private val animeGacha = GachaState<Anime>()

/** Anime dan donghua saja; 18+ dan Drama tidak pernah ikut diundi. */
private fun fits(a: Anime) = a.title.isNotBlank() && a.cover.isNotBlank() && (a.category == ContentCategory.ANIME || a.category == ContentCategory.DONGHUA) && a.genres.none(GenreLogic::isAdult)

/** Judul yang sudah ada di rak Beranda: nama yang lewat selagi mengacak, dan cadangan bila katalognya tidak terjangkau. */
private fun homePool(): List<Anime> =
    (HomeStore.hot.orEmpty() + HomeStore.season.toList() + HomeStore.donghuaSeason.orEmpty() + listOf("anime", "donghua", "end", "movie").flatMap { HomeStore.shelf[it].orEmpty() })
        .filter(::fits).distinctBy { it.id }

private suspend fun <T> quiet(block: suspend () -> T): T? = try { block() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

/** Halaman acak dari katalog, lalu satu judul di dalamnya beserta rating dan sinopsisnya. Judul yang halamannya sudah hilang dilewati. */
private suspend fun drawAnime(recent: List<String>): Anime? {
    WatchHistory.ensure()
    val home = homePool()
    val cat = if (Random.nextInt(4) == 0) ContentCategory.DONGHUA else ContentCategory.ANIME
    val page = withTimeoutOrNull(4_000) { quiet { SourceRegistry.searchFiltered(cat, "", "", "", if (Random.nextBoolean()) "popular" else "latest", Random.nextInt(1, 13)).items } }.orEmpty().filter(::fits)
    val pool = (if (page.size >= 5) page else page + home).distinctBy { it.id }
    val seen = WatchHistory.entries.mapTo(HashSet()) { "${it.animeId}" }
    val tried = ArrayList<String>()
    var spare: Anime? = null
    repeat(3) {
        val a = GachaLogic.pick(pool.filter { "${it.id}" !in tried }, { "${it.id}" }, recent, seen) { Random.nextInt(it) } ?: return spare
        tried += "${a.id}"
        var missing = false
        val full = withTimeoutOrNull(3_000) { try { SourceRegistry.info(a.id, a.category, a.sourceId, a.sourceKey) } catch (e: CancellationException) { throw e } catch (_: Exception) { missing = true; null } }
        if (full != null && fits(full.copy(category = a.category, cover = full.cover.ifBlank { a.cover }))) return MetadataCache.hydrate(listOf(a)).first()
        // sumbernya lambat: judulnya tetap sah, hanya keterangannya belum lengkap
        if (full == null && !missing && spare == null) spare = MetadataCache.hydrate(listOf(a)).first()
    }
    return spare
}

@Composable
internal fun AnimeGacha() {
    val open = LocalOpenAnime.current
    Column(Modifier.padding(top = 26.dp)) {
        Text("Gacha Anime", style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp, lineHeight = 28.sp), modifier = Modifier.padding(bottom = 12.dp))
        GachaCard(
            animeGacha, "Bingung mau nonton apa? Acak kartunya, nanti dipilihkan satu.", "Tonton", "play",
            keyOf = { "${it.id}" },
            faceOf = { a ->
                GachaFace(
                    a.title, fmtScore(a.score),
                    listOfNotNull(if (a.category == ContentCategory.DONGHUA) "Donghua" else a.type.ifEmpty { null }, a.year?.takeIf { it > 0 }?.toString(), a.genres.take(3).joinToString(", ").ifEmpty { null }).joinToString(" · "),
                    a.synopsis.trim(),
                )
            },
            names = { homePool().map { it.title } }, draw = ::drawAnime,
            art = { a, m -> PosterImage(uprightCover(a), a.title, m) },
            onOpen = { open(it, "gacha") }, onPlay = { PlayerHost.openFirst(it) },
        )
    }
}
