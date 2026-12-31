package com.ninonime.app.ui.komik

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.GachaEmpty
import com.ninonime.app.data.GachaLogic
import com.ninonime.app.data.GenreArt
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikDetail
import com.ninonime.app.data.komik.KomikFilters
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.source.GenreLogic
import com.ninonime.app.ui.common.GachaCard
import com.ninonime.app.ui.common.GachaFace
import com.ninonime.app.ui.common.GachaState
import com.ninonime.app.ui.cover.ComicImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.random.Random

private class Drawn(val item: KomikItem, val detail: KomikDetail?)
private val komikGacha = GachaState<Drawn>()
private fun keyOf(c: KomikItem) = "${c.src}|${c.id}"

/** Judul yang sudah dimuat di Beranda untuk sumber ini. */
private fun homePool(src: String): List<KomikItem> =
    (KomikCache.homeTop[src].orEmpty() + KomikCache.homeList(src, "", "update").items + HOME_KINDS.flatMap { (id, _) -> KomikCache.homeList(src, id, "update").items })
        .filter { it.title.isNotBlank() && it.cover.isNotBlank() }.distinctBy(::keyOf)

/** Batas waktu di dalam sumbernya juga berupa pembatalan; diteruskan hanya bila pengundiannya sendiri yang dibatalkan. */
private suspend fun <T> quiet(block: suspend () -> T): T? = try { block() } catch (e: CancellationException) { currentCoroutineContext().ensureActive(); null } catch (_: Exception) { null }

/** Genre sumber ini untuk lembar pilihan; id-nya nama genre, karena id aslinya berbeda di tiap sumber. Label format dan genre dewasa tidak ikut. */
private suspend fun komikGenres(src: String): List<Pair<String, String>> {
    val g = KomikFilters.group(KomikApi.filters(src).genres)
    return listOf("genre", "demo", "tema").flatMap { g[it].orEmpty() }.map { it.name.trim() }.filterNot(GenreLogic::isAdult).distinctBy { it.lowercase() }.sortedBy { it.lowercase() }.map { it to it }
}

/** Halaman acak dari yang populer di sumber ini, lalu satu komik beserta rating dan sinopsisnya. Yang belum punya chapter atau bertanda dewasa dilewati. */
private suspend fun drawKomik(src: String, recent: List<String>, want: List<String>): Drawn? {
    var ids = emptyList<String>(); var single = false
    if (want.isNotEmpty()) {
        val f = quiet { KomikApi.filters(src) } ?: return null
        ids = want.map { n -> GenreArt.find(f.genres, n) { it.name }?.id ?: throw GachaEmpty("Genre $n tidak ada di ${srcName(src)}. Coba genre lain.") }
        single = ids.size > f.maxGenres          // sumbernya hanya bisa menyaring satu genre: yang kedua dicocokkan dengan genre di kartunya
    }
    val home = homePool(src).filter { want.isEmpty() || GachaLogic.matches(it.genres, want) }
    var page = emptyList<KomikItem>(); var answered = false
    withTimeoutOrNull(if (want.isEmpty()) 4_500L else 11_000L) {
        val tries = GachaLogic.pages(if (want.isEmpty()) 10 else if (single) 4 else 6 / want.size) { Random.nextInt(it) }
        for (p in if (want.isEmpty()) tries.take(1) else tries) {
            val got = if (!single) quiet { KomikApi.browse(src, sort = "popular", page = p, genres = ids).items }
            else coroutineScope { (p * 3 - 2..p * 3).map { n -> async { quiet { KomikApi.browse(src, sort = "popular", page = n, limit = 60, genres = ids.take(1)).items } } }.awaitAll() }
                .filterNotNull().takeIf { it.isNotEmpty() }?.flatten()?.filter { GachaLogic.matches(it.genres, want) }
            if (got == null) continue
            answered = true; page = (page + got.filter { it.title.isNotBlank() && it.cover.isNotBlank() }).distinctBy(::keyOf)
            if (page.size >= 5) break
        }
    }
    val pool = (if (page.size >= 5) page else page + home).distinctBy(::keyOf)
    if (pool.isEmpty() && answered && want.isNotEmpty()) throw GachaEmpty("Belum ada komik bergenre ${want.joinToString(" dan ")} di ${srcName(src)}. Coba genre lain.")
    val seen = (KomikLibrary.hist + KomikCache.reads).mapTo(HashSet()) { "${it.src}|${it.id}" }
    val tried = ArrayList<String>()
    var spare: Drawn? = null
    repeat(3) {
        val c = GachaLogic.pick(pool.filter { keyOf(it) !in tried }, ::keyOf, recent, seen) { Random.nextInt(it) } ?: return spare
        tried += keyOf(c)
        var broken = false
        val d = withTimeoutOrNull(3_000) { try { KomikApi.detail(c.src, c.id) } catch (e: CancellationException) { currentCoroutineContext().ensureActive(); null } catch (_: Exception) { broken = true; null } }
        if (d != null && d.chapters.isNotEmpty() && d.tags.none(GenreLogic::isAdult)) return Drawn(c, d)
        if (d == null && !broken && spare == null) spare = Drawn(c, null)
    }
    return spare
}

/** Gacha Komik di Beranda Ninokuu, mengundi dari sumber yang sedang dipilih. */
@Composable
internal fun KomikGacha(src: String, modifier: Modifier, onOpen: (KomikItem) -> Unit, onRead: (KomikItem) -> Unit) = Column(modifier) {
    SectionTitle("Gacha Komik", Modifier.padding(bottom = 12.dp))
    GachaCard(
        komikGacha, "Bingung mau baca apa? Acak kartunya, nanti dipilihkan satu.", "Baca", KomikIcons.READ,
        keyOf = { keyOf(it.item) },
        faceOf = { g ->
            val c = g.item; val d = g.detail
            val score = listOfNotNull(d?.score, c.score).firstOrNull { s -> (s.replace(',', '.').toDoubleOrNull() ?: 0.0) > 0 }.orEmpty().replace('.', ',')
            GachaFace(
                c.title, score,
                listOf(typeName(c.type.ifEmpty { d?.type.orEmpty() }), KomikFilters.shown(d?.tags.orEmpty().ifEmpty { c.genres }).take(3).joinToString(", "), srcName(c.src)).filter { it.isNotEmpty() }.joinToString(" · "),
                d?.desc.orEmpty().trim(),
            )
        },
        pool = { homePool(src).map { Drawn(it, null) } }, draw = { recent, want -> drawKomik(src, recent, want) },
        genreTitle = "Genre komik", genres = { komikGenres(src) },
        art = { g, m -> ComicImage(g.item.src, g.item.id, g.item.cover, g.item.title, m, w = 360) },
        onOpen = { onOpen(it.item) }, onPlay = { onRead(it.item) },
    )
}
