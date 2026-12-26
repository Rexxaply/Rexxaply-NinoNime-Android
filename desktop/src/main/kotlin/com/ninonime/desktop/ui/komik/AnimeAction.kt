package com.ninonime.desktop.ui.komik

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.AnimeNext
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.Toasts
import kotlinx.coroutines.launch

/** Jalan dari halaman komik ke animenya; menyusul setelah komiknya termuat. */
@Composable
internal fun AnimeAction(route: Route.Comic, info: Comics.Info) {
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    if (route.fromAnime) { AnimeButton("Tonton Animenya", false) { if (nav.current == route) nav.back() }; return }
    val s = remember(info, info.title) { AnimeNext() }
    LaunchedEffect(s, info.detail != null) { if (info.detail != null) s.load(info.src, info.title) }
    val soon = s.soon
    if (s.ready) AnimeButton(s.label, s.busy) {
        scope.launch {
            val a = s.open(); val ask = s.ask()
            if (nav.current != route) return@launch
            if (a != null) nav.watch(a)
            else if (ask.words.isNotEmpty()) { nav.findAnime(ask); Toasts.show("Judul yang persis sama tidak ada. Mungkin salah satu dari ini?") }
        }
    } else if (soon != null) SoonNote(soon)
}

@Composable
internal fun AnimeButton(label: String, busy: Boolean, onClick: () -> Unit) = GhostButton(if (busy) "Mencari animenya…" else label, icon = "tv", enabled = !busy, onClick = onClick)

@Composable
internal fun SoonNote(text: String) {
    val m = LocalMetrics.current
    Box(Modifier.height(m.button.dp).padding(horizontal = 4.dp), Alignment.Center) { Text(text, color = Nn.Mu, fontSize = m.small.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
}
