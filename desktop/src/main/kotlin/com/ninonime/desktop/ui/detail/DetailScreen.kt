package com.ninonime.desktop.ui.detail

import com.ninonime.desktop.ui.favorites.ListArt
import com.ninonime.desktop.ui.common.Panel
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.app.ui.common.ListPicker
import com.ninonime.app.data.AnimeLists
import androidx.compose.ui.Modifier
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeExtras
import com.ninonime.app.data.CommentJump
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.DetailTab
import com.ninonime.app.data.WatchHistory
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.player.Player
import com.ninonime.desktop.ui.comment.CommentSection
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.music.LiveDeck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun DetailScreen(start: Anime, fromComic: Boolean = false) {
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val model = remember(start.id) { DetailModel.of(start) }
    val x = model.extras; val manga = model.manga
    LaunchedEffect(model) { model.load() }
    val room = remember(start.id) { CommentJump.take(start.id) }
    var opening by remember { mutableIntStateOf(0) }
    val listed = model.full && (model.anime.category == ContentCategory.ANIME || model.anime.category == ContentCategory.DONGHUA)

    // studio, relasi, dan manganya menyusul setelah halamannya tampil, tanpa menahan daftar episode
    LaunchedEffect(model, listed) { if (listed) { delay(500); x.loadRelations(model.anime) } }
    LaunchedEffect(model, listed, x.manga) { if (listed) manga.load(model.anime, x) }

    suspend fun need(t: InfoTab) = when (t.data) {
        DetailTab.CAST -> x.loadCast(model.anime); DetailTab.OST -> x.loadThemes(model.anime); DetailTab.SEASON -> x.loadRelations(model.anime); DetailTab.COVER -> x.loadPictures(model.anime); else -> Unit
    }
    val act = DetailActions(
        play = { n -> Player.watch(model.anime, n) }, retry = model::load,
        related = { r ->
            if (opening == 0) scope.launch {
                opening = r.id
                val a = try { AnimeExtras.resolveRelated(model.anime, r) } catch (e: CancellationException) { throw e } catch (_: Exception) { null } finally { opening = 0 }
                if (a != null) nav.open(a) else Toasts.show("Anime ini belum tersedia di aplikasi.")
            }
        },
        manga = {
            if (fromComic) nav.back() else scope.launch {
                val t = manga.open()
                if (t != null) nav.read(t.src, t.id, t.title, t.cover)
                else { val ask = manga.ask(); nav.findComic(ask); Toasts.show(if (ask.near.isEmpty()) "Komik ini belum ditemukan. Coba kata kunci atau sumber lain." else "Judul yang persis sama tidak ada. Mungkin salah satu dari ini?") }
            }
        },
        need = { t -> scope.launch { need(t) } },
        reload = { t -> t.data?.let { scope.launch { x.refresh(model.anime, it) } } },
    )
    val listable = model.full && AnimeLists.fits(model.anime); var listing by remember { mutableStateOf(false) }
    LaunchedEffect(listable) { if (listable && AnimeLists.lists == null) AnimeLists.load() }
    val deck = remember(scope) { LiveDeck(scope) }
    DetailContent(
        DetailData(model.anime, model.episodes, model.thumbs, model.related, model.error, WatchHistory.entries.firstOrNull { it.animeId == start.id }),
        nav::open, act, DetailMore.of(x, manga, opening), if (room != null) InfoTab.COMMENTS else null, deck,
        comments = { eps -> CommentSection(model.anime, eps.all.asReversed(), room ?: 0) }, save = { SaveButton(model.anime); if (listable) GhostButton("Koleksi", icon = "layers", active = AnimeLists.lists.orEmpty().any { start.id in it.ids }) { listing = true } },
    )
    if (listing) Panel("Masukkan ke koleksi", { listing = false }) { ListPicker(model.anime, ListArt, Modifier.fillMaxWidth()) }
}
