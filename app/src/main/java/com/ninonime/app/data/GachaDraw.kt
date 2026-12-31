package com.ninonime.app.data

import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikDetail
import com.ninonime.app.data.komik.KomikFilters
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.source.GenreLogic
import com.ninonime.app.data.source.MetadataCache
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.data.source.drama.DramaShelf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.random.Random

/** Yang ditulis di bawah sampul hasil gacha. [score] dan [synopsis] boleh kosong. */
class GachaFace(val title: String, val score: String, val line: String, val synopsis: String)

/** Komik hasil undian; [detail] null = sumbernya terlalu lambat untuk keterangan lengkapnya. */
class GachaComic(val item: KomikItem, val detail: KomikDetail?)

/** Mengundi satu judul dari sumbernya beserta keterangannya. Aturannya di [GachaLogic]; dipakai HP dan PC. [GachaEmpty] = tidak ada yang cocok dengan genrenya. */
object GachaDraw {
    /** 18+ tidak pernah ikut diundi. */
    fun fits(a: Anime) = a.title.isNotBlank() && a.cover.isNotBlank() && a.category != ContentCategory.MATURE && a.genres.none(GenreLogic::isAdult)

    fun face(a: Anime): GachaFace {
        val kind = when { a.category == ContentCategory.DONGHUA -> "Donghua"; a.category == ContentCategory.DRAMA && a.type.equals("Movie", true) -> "Film"; else -> a.type }
        return GachaFace(
            a.title, fmtScore(a.score),
            listOfNotNull(kind.ifEmpty { null }, a.year?.takeIf { it > 0 }?.toString(), a.genres.take(3).joinToString(", ").ifEmpty { null }).joinToString(" · "),
            a.synopsis.trim(),
        )
    }

    fun keyOf(c: KomikItem) = "${c.src}|${c.id}"
    fun comics(l: List<KomikItem>) = l.filter { it.title.isNotBlank() && it.cover.isNotBlank() }.distinctBy(::keyOf)

    fun face(g: GachaComic, source: String): GachaFace {
        val c = g.item; val d = g.detail
        val score = listOfNotNull(d?.score, c.score).firstOrNull { s -> (s.replace(',', '.').toDoubleOrNull() ?: 0.0) > 0 }.orEmpty().replace('.', ',')
        val type = c.type.ifEmpty { d?.type.orEmpty() }.replaceFirstChar { it.uppercase() }
        return GachaFace(c.title, score, listOf(type, KomikFilters.shown(d?.tags.orEmpty().ifEmpty { c.genres }).take(3).joinToString(", "), source).filter { it.isNotEmpty() }.joinToString(" · "), d?.desc.orEmpty().trim())
    }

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

    /** Anime atau donghua dari katalognya. [home] = judul yang sudah dimuat di Beranda. */
    suspend fun anime(home: List<Anime>, recent: List<String>, want: List<String>): Anime? {
        val kinds = GachaLogic.watchKinds(want).ifEmpty { throw GachaEmpty("Kedua genre itu belum bisa digabung. Coba ganti salah satunya.") }
        // donghua keluar kira-kira sekali dari empat kali, kecuali genrenya hanya ada di sana
        val first = kinds.firstOrNull { it.first == (Random.nextInt(4) == 0) } ?: kinds.first()
        val sort = if (Random.nextBoolean()) "popular" else "latest"
        fun page(k: Pair<Boolean, List<String>>, n: Int): suspend () -> List<Anime> = {
            val cat = if (k.first) ContentCategory.DONGHUA else ContentCategory.ANIME
            SourceRegistry.searchGenres(cat, "", "", "", sort, k.second, n).items
        }
        val far = when (want.size) { 0 -> 12; 1 -> 6; else -> 2 }
        return drawFrom(GachaLogic.pages(far) { Random.nextInt(it) }.map { page(first, it) } + (kinds - first).map { page(it, 1) }, home, recent, want, check = false)
    }

    /** Seri atau film dari rak dan genre halaman Drama & Film. */
    suspend fun drama(home: List<Anime>, recent: List<String>, want: List<String>): Anime? {
        val pages = if (want.isEmpty()) listOf(suspend { SourceRegistry.dramaShelf(DramaShelf.values().random(), Random.nextInt(1, 6)).items })
        else GachaLogic.pages(if (want.size == 1) 5 else 3) { Random.nextInt(it) }.flatMap { n -> want.shuffled().map { g -> suspend { SourceRegistry.browse(Browse(DramaShelf.GENRE, q = g), n).items } } }
        return drawFrom(pages, home, recent, want, check = want.isNotEmpty())
    }

    /** Genre sumber ini untuk lembar pilihan; id-nya nama genre, karena id aslinya berbeda di tiap sumber. Label format dan genre dewasa tidak ikut. */
    suspend fun comicGenres(src: String): List<Pair<String, String>> {
        val g = KomikFilters.group(KomikApi.filters(src).genres)
        return listOf("genre", "demo", "tema").flatMap { g[it].orEmpty() }.map { it.name.trim() }.filterNot(GenreLogic::isAdult).distinctBy { it.lowercase() }.sortedBy { it.lowercase() }.map { it to it }
    }

    /** Halaman acak dari yang populer di sumber ini, lalu satu komik beserta rating dan sinopsisnya. Yang belum punya chapter atau bertanda dewasa dilewati. [source] = nama sumbernya, [loaded] = yang sudah dimuat di Beranda, [seen] = yang pernah dibaca ("sumber|id"). */
    suspend fun comic(src: String, source: String, loaded: List<KomikItem>, seen: Set<String>, recent: List<String>, want: List<String>): GachaComic? {
        var ids = emptyList<String>(); var single = false
        if (want.isNotEmpty()) {
            val f = quiet { KomikApi.filters(src) } ?: return null
            ids = want.map { n -> GenreArt.find(f.genres, n) { it.name }?.id ?: throw GachaEmpty("Genre $n tidak ada di ${source}. Coba genre lain.") }
            single = ids.size > f.maxGenres          // sumbernya hanya bisa menyaring satu genre: yang kedua dicocokkan dengan genre di kartunya
        }
        val home = comics(loaded).filter { want.isEmpty() || GachaLogic.matches(it.genres, want) }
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
        if (pool.isEmpty() && answered && want.isNotEmpty()) throw GachaEmpty("Belum ada komik bergenre ${want.joinToString(" dan ")} di ${source}. Coba genre lain.")
        val tried = ArrayList<String>()
        var spare: GachaComic? = null
        repeat(3) {
            val c = GachaLogic.pick(pool.filter { keyOf(it) !in tried }, ::keyOf, recent, seen) { Random.nextInt(it) } ?: return spare
            tried += keyOf(c)
            var broken = false
            val d = withTimeoutOrNull(3_000) { try { KomikApi.detail(c.src, c.id) } catch (e: CancellationException) { currentCoroutineContext().ensureActive(); null } catch (_: Exception) { broken = true; null } }
            if (d != null && d.chapters.isNotEmpty() && d.tags.none(GenreLogic::isAdult)) return GachaComic(c, d)
            if (d == null && !broken && spare == null) spare = GachaComic(c, null)
        }
        return spare
    }
}
