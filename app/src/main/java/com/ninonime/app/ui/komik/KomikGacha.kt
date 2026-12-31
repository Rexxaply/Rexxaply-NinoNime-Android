package com.ninonime.app.ui.komik

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.GachaLogic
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
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.random.Random

private class Drawn(val item: KomikItem, val detail: KomikDetail?)
private val komikGacha = GachaState<Drawn>()
private fun keyOf(c: KomikItem) = "${c.src}|${c.id}"

/** Judul yang sudah dimuat di Beranda untuk sumber ini. */
private fun homePool(src: String): List<KomikItem> =
    (KomikCache.homeTop[src].orEmpty() + KomikCache.homeList(src, "", "update").items + HOME_KINDS.flatMap { (id, _) -> KomikCache.homeList(src, id, "update").items })
        .filter { it.title.isNotBlank() && it.cover.isNotBlank() }.distinctBy(::keyOf)

/** Halaman acak dari yang populer di sumber ini, lalu satu komik beserta rating dan sinopsisnya. Yang belum punya chapter atau bertanda dewasa dilewati. */
private suspend fun drawKomik(src: String, recent: List<String>): Drawn? {
    val home = homePool(src)
    val page = withTimeoutOrNull(4_500) { try { KomikApi.browse(src, sort = "popular", page = Random.nextInt(1, 11)).items } catch (e: CancellationException) { throw e } catch (_: Exception) { null } }
        .orEmpty().filter { it.title.isNotBlank() && it.cover.isNotBlank() }
    val pool = (if (page.size >= 5) page else page + home).distinctBy(::keyOf)
    val seen = (KomikLibrary.hist + KomikCache.reads).mapTo(HashSet()) { "${it.src}|${it.id}" }
    val tried = ArrayList<String>()
    var spare: Drawn? = null
    repeat(3) {
        val c = GachaLogic.pick(pool.filter { keyOf(it) !in tried }, ::keyOf, recent, seen) { Random.nextInt(it) } ?: return spare
        tried += keyOf(c)
        var broken = false
        val d = withTimeoutOrNull(3_000) { try { KomikApi.detail(c.src, c.id) } catch (e: CancellationException) { throw e } catch (_: Exception) { broken = true; null } }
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
        pool = { homePool(src).map { Drawn(it, null) } }, draw = { drawKomik(src, it) },
        art = { g, m -> ComicImage(g.item.src, g.item.id, g.item.cover, g.item.title, m, w = 360) },
        onOpen = { onOpen(it.item) }, onPlay = { onRead(it.item) },
    )
}
