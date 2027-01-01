package com.ninonime.desktop.shell

import com.ninonime.desktop.ui.favorites.ListScreen
import com.ninonime.desktop.ui.party.RoadmapScreen
import com.ninonime.desktop.ui.party.RecapScreen
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.ui.account.AccountScreen
import com.ninonime.desktop.ui.account.SettingScreen
import com.ninonime.desktop.ui.browse.BrowseScreen
import com.ninonime.desktop.ui.comment.DiscussScreen
import com.ninonime.desktop.ui.comment.ThreadScreen
import com.ninonime.desktop.ui.detail.DetailScreen
import com.ninonime.desktop.ui.drama.DramaScreen
import com.ninonime.desktop.ui.favorites.FavoritesScreen
import com.ninonime.desktop.ui.home.HomeScreen
import com.ninonime.desktop.ui.komik.ComicScreen
import com.ninonime.desktop.ui.komik.ComicsScreen
import com.ninonime.desktop.ui.leader.LeaderScreen
import com.ninonime.desktop.ui.party.PersonScreen
import com.ninonime.desktop.ui.link.PhoneScreen
import com.ninonime.desktop.ui.schedule.ScheduleScreen
import com.ninonime.desktop.ui.search.SearchScreen

private val Ease = CubicBezierEasing(.2f, .8f, .2f, 1f)

/** Halaman berganti dengan gerakan: yang baru naik masuk, yang ditumpuk (Info, Lihat semua) mendekat, dan Kembali membalik arahnya. */
@Composable
fun Pages(nav: Navigator) {
    // posisi gulir tiap halaman kembali seperti semula saat dibuka lagi; yang sudah ditutup dibuang
    val holder = rememberSaveableStateHolder()
    var kept by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(nav.stack) {
        val now = nav.stack.mapTo(HashSet()) { it.key() }
        (kept - now).filter { it.startsWith("tumpuk") }.forEach { holder.removeState(it) }
        kept = kept + now
    }
    val depth = nav.stack.size
    AnimatedContent(nav.current to depth, Modifier.fillMaxSize(), contentKey = { it.first.key() }, transitionSpec = {
        val deeper = targetState.second - initialState.second
        when {
            deeper > 0 -> (fadeIn(tween(260, 40)) + scaleIn(tween(420, easing = Ease), .965f)) togetherWith (fadeOut(tween(160)) + scaleOut(tween(300), 1.03f))
            deeper < 0 -> (fadeIn(tween(240, 40)) + scaleIn(tween(380, easing = Ease), 1.03f)) togetherWith (fadeOut(tween(150)) + scaleOut(tween(280), .97f))
            else -> (fadeIn(tween(260, 50)) + slideInVertically(tween(420, easing = Ease)) { it / 18 }) togetherWith fadeOut(tween(120))
        }
    }) { (route, _) ->
        holder.SaveableStateProvider(route.key()) {
            PageRoom(route) {
                when (route) {
                    Route.Home -> HomeScreen()
                    Route.Search -> SearchScreen()
                    Route.Account -> AccountScreen()
                    Route.Phone -> PhoneScreen()
                    Route.Leaders -> LeaderScreen()
                    Route.Discuss -> DiscussScreen()
                    is Route.Thread -> ThreadScreen(route.id)
                    is Route.Person -> PersonScreen(route.voice, route.id)
                    is Route.AnimeList -> ListScreen(route.id)
                    is Route.Recap -> RecapScreen(route.friend)
                    Route.Roadmap -> RoadmapScreen()
                    is Route.Settings -> SettingScreen(route.page)
                    Route.Schedule -> ScheduleScreen()
                    Route.Favorites -> FavoritesScreen()
                    Route.Comics -> ComicsScreen()
                    is Route.Comic -> ComicScreen(route)
                    is Route.Detail -> DetailScreen(route.anime, route.fromComic)
                    is Route.Browse -> if (route.kind == "drama") DramaScreen() else BrowseScreen(route)
                }
            }
        }
    }
}

private fun Route.key(): String = when (this) { is Route.Detail -> "tumpuk-${anime.id}"; is Route.Browse -> "tumpuk-$kind-$q"; Route.Phone -> "tumpuk-hp"; Route.Leaders -> "tumpuk-peringkat"; is Route.AnimeList -> "tumpuk-koleksi-$id"; is Route.Recap -> "tumpuk-rekap-$friend"; Route.Roadmap -> "tumpuk-peta"; Route.Discuss -> "tumpuk-diskusi"; is Route.Thread -> "tumpuk-diskusi-$id"; is Route.Person -> "tumpuk-orang-$voice-$id"; is Route.Settings -> "tumpuk-atur-$page"; is Route.Comic -> "tumpuk-komik-$src-$id"; else -> toString() }
