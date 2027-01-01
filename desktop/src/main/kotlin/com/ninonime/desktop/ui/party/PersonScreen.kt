package com.ninonime.desktop.ui.party

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.People
import com.ninonime.app.data.PersonPage
import com.ninonime.app.ui.common.PersonSkeleton
import com.ninonime.app.ui.common.PersonTaps
import com.ninonime.app.ui.common.PersonView
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.BackPill
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.MovingCover
import com.ninonime.desktop.ui.common.Notice
import com.ninonime.desktop.ui.common.Toasts
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Halaman satu karakter, atau satu pengisi suara bila [voice]. Animenya dicari di sumber NinoNime saat diklik. */
@Composable
internal fun PersonScreen(voice: Boolean, id: Int) {
    val s = remember(voice, id) { People.of(voice, id) }
    val nav = LocalNavigator.current; val scope = rememberCoroutineScope()
    LaunchedEffect(s) { s.load() }
    val taps = PersonTaps(
        voice = { nav.go(Route.Person(true, it)) }, character = { nav.go(Route.Person(false, it)) },
        show = { a -> scope.launch { s.tap(a, nav::open, { nav.findAnime(it); Toasts.show("Judul yang persis sama tidak ada. Mungkin salah satu dari ini?") }, { Toasts.show(it) }) } },
        more = { scope.launch { s.more() } },
    )
    PersonContent(s.page, voice, s.opening, s.failed, s.missing, taps) { scope.launch { s.load() } }
}

@Composable
internal fun PersonContent(p: PersonPage?, voice: Boolean, opening: Int, failed: Boolean, missing: Boolean, taps: PersonTaps, onRetry: () -> Unit) = Box(Modifier.fillMaxSize()) {
    val m = LocalMetrics.current; val list = rememberLazyListState(); val side = (m.pad * 1.2f).coerceAtLeast(18f).dp
    when {
        p != null -> {
            val today = remember(p) { p.born == LocalDate.now().let { it.monthValue to it.dayOfMonth } }
            PersonView(p, voice, list, side, 0.dp, today, opening, failed, taps) { url, _, width, mod ->
                // gambar lebar di belakang judul dipotong memenuhi tempatnya, foto ditampilkan utuh
                if (width >= 400f) MovingCover(url, m.content, false, mod) else Cover(url, null, width, mod)
            }
            VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
        }
        failed -> Box(Modifier.align(Alignment.Center)) { Notice("Halaman ini belum bisa dimuat", "AniList tidak menjawab. Cek internetmu, lalu coba lagi.", icon = "refresh", action = "Coba lagi", onAction = onRetry) }
        missing -> Box(Modifier.align(Alignment.Center)) { Notice("Tidak ditemukan", "Datanya sudah tidak ada di AniList.", icon = "search") }
        else -> PersonSkeleton(side, 0.dp, !Looks.moving)
    }
    // tombolnya diam saat isinya digulir di bawahnya, jadi alasnya harus pekat
    if (LocalNavigator.current.stack.size > 1) BackPill(Modifier.padding(start = side, top = 10.dp).background(Nn.Bg.copy(alpha = .9f), RoundedCornerShape(20.dp)))
}
