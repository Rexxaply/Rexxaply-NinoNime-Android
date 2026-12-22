package com.ninonime.desktop.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import com.ninonime.desktop.layout.HeroLayout
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.ui.common.rememberPointerParallax
import com.ninonime.desktop.ui.common.trackPointer
import kotlinx.coroutines.delay

/**
 * Banner rekomendasi dengan tiga lapis yang bergerak berbeda kecepatan: latar buram paling lambat, sampul di tengah, teks paling dekat.
 * [scrolled] = jarak gulir halaman (dp). Berganti sendiri tiap 7 detik selama jendelanya dipakai dan banner tidak disentuh kursor.
 */
@Composable
fun HeroBanner(items: List<Anime>, scrolled: () -> Float, onPlay: (Anime) -> Unit, onOpen: (Anime) -> Unit) {
    val m = LocalMetrics.current
    val layout = remember(m, items.size) { HeroLayout(m, items.size) }
    var turn by rememberSaveable { mutableIntStateOf(0) }
    val at = turn.mod(items.size)
    val pointer = rememberPointerParallax()
    val active = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(turn, active, pointer.inside) {
        if (active && !pointer.inside && items.size > 1) { delay(7000); if (scrolled() < 200f) turn++ }
    }
    Box(Modifier.fillMaxWidth().height(layout.height.dp).clipToBounds().trackPointer(pointer)) {
        HeroBackdrop(items[at].cover, layout, pointer, scrolled)
        HeroCovers(items, at, layout, pointer, scrolled) { i -> if (i == at) onOpen(items[i]) else turn += (i - at).mod(items.size) }
        HeroText(items[at], layout, pointer, scrolled, onPlay, onOpen)
    }
}
