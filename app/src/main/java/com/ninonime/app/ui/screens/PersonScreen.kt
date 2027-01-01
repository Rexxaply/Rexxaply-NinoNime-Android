package com.ninonime.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.People
import com.ninonime.app.data.komik.KomikRoute
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.common.MascotNote
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.common.PersonSkeleton
import com.ninonime.app.ui.common.PersonTaps
import com.ninonime.app.ui.common.PersonView
import com.ninonime.app.ui.common.reduceMotion
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Halaman satu karakter, atau satu pengisi suara bila [voice]. Animenya dicari di sumber NinoNime saat diketuk. */
@Composable
internal fun PersonScreen(voice: Boolean, id: Int, onBack: () -> Unit) {
    val s = remember(voice, id) { People.of(voice, id) }
    val scope = rememberCoroutineScope(); val list = rememberLazyListState()
    val open = LocalOpenAnime.current; val go = LocalOpenTab.current
    LaunchedEffect(s) { s.load() }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val p = s.page
    val edge = with(LocalDensity.current) { 210.dp.roundToPx() }
    val solid by remember(list, edge) { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > edge } }
    val bar = animateFloatAsState(if (solid) 1f else 0f, tween(250), label = "orang")
    Box(Modifier.fillMaxSize().background(Nn.Bg)) {
        when {
            p != null -> Box(Modifier.navigationBarsPadding()) {
                PersonView(
                    p, voice, list, 20.dp, top, remember(p) { p.born == LocalDate.now().let { it.monthValue to it.dayOfMonth } }, s.opening, s.failed,
                    PersonTaps(
                        voice = { go("person/v/$it") }, character = { go("person/c/$it") },
                        show = { a -> scope.launch { s.tap(a, { open(it, "orang") }, { ask -> go("a-find/" + KomikRoute.enc(ask.category.name, ask.words.joinToString("\n"))) }, { NnToast.show(it) }) } },
                        more = { scope.launch { s.more() } },
                    ),
                ) { url, name, _, m -> CoverImage(url, name, m) }
            }
            s.failed -> Box(Modifier.align(Alignment.Center)) { MascotNote("Halaman ini belum bisa dimuat", "AniList tidak menjawab. Cek internetmu, lalu coba lagi.", failed = true, action = "Coba lagi") { scope.launch { s.load() } } }
            s.missing -> Box(Modifier.align(Alignment.Center)) { MascotNote("Tidak ditemukan", "Datanya sudah tidak ada di AniList.", icon = "search") }
            else -> PersonSkeleton(20.dp, top, reduceMotion())
        }
        TopBar(p?.name.orEmpty(), bar, onBack)
    }
}
