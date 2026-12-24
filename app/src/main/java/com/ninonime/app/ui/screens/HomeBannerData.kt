package com.ninonime.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.HomeStore
import com.ninonime.app.data.source.MetadataCache
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.ui.common.BANNER_COUNT
import com.ninonime.app.ui.common.BannerItem
import com.ninonime.app.ui.common.HdCoverImage
import com.ninonime.app.ui.common.HomeBanner
import com.ninonime.app.ui.common.LocalOpenAnime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private suspend fun <T> orNull(block: suspend () -> T): T? =
    try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { null }

/**
 * Isi banner Beranda NinoNime: judul yang sedang tayang, mendahulukan yang belum masuk Top 10 (tidak dobel).
 * null = sedang dimuat, kosong = gagal dimuat (Beranda tampil tanpa banner). Biasanya sudah siap dari Preload.
 */
@Composable
internal fun rememberBannerAnime(): List<Anime>? {
    var list by remember { mutableStateOf(HomeStore.banner) }
    LaunchedEffect(Unit) {
        if (list != null) return@LaunchedEffect
        val pool = (HomeStore.season.toList().ifEmpty { orNull { SourceRegistry.season(1).items }.orEmpty() })
            .filter { it.cover.isNotBlank() && it.category != ContentCategory.MATURE }.distinctBy { it.id }
        val hot = HomeStore.hot ?: orNull { SourceRegistry.hot() }?.also { HomeStore.hot = it }.orEmpty()
        fun norm(t: String) = t.lowercase().filter { it.isLetterOrDigit() }
        val top = hot.map { norm(it.title) }.toSet()
        val (dup, fresh) = pool.partition { norm(it.title) in top }
        val picked = (fresh + dup).take(BANNER_COUNT)
        if (picked.isNotEmpty()) HomeStore.banner = picked
        list = picked
    }
    return list
}

/** Banner NinoNime. Metadata dibaca di sini (bukan di HomeScreen) supaya pembaruannya hanya menggambar ulang banner. */
@Composable
internal fun AnimeBanner(raw: List<Anime>, modifier: Modifier = Modifier, top: @Composable () -> Unit) {
    val open = LocalOpenAnime.current
    val scope = rememberCoroutineScope()
    var opening by remember { mutableStateOf(false) }      // penjaga ketuk ganda selama daftar episode dimuat
    val metaVersion = MetadataCache.version
    LaunchedEffect(raw) { MetadataCache.enrichInBackground(raw) }
    val shown = remember(raw, metaVersion) { MetadataCache.hydrate(raw) }
    HomeBanner(
        shown.map { a ->
            val score = a.score?.takeIf { it > 0 }?.let { "★ " + String.format(java.util.Locale.US, "%.1f", it) }
            BannerItem(
                key = "${a.id}", cover = a.cover, title = a.title,
                info = (listOfNotNull(score) + a.genres.take(3)).joinToString(" · "),
                art = { m, ready -> HdCoverImage(a.cover, a.title, m, onReady = ready) },
                onOpen = { open(a, "hb") },
                onAction = {
                    if (!opening) { opening = true; scope.launch { try { playFirst(a, resume = true) } finally { opening = false } } }
                },
                chips = listOfNotNull(if (a.airing) "Sedang tayang" else null, a.eps?.takeIf { it > 0 }?.let { "$it episode" }, a.year?.takeIf { it > 0 }?.toString()),
                detail = true,
            )
        },
        "Tonton", modifier, top,
    )
}
