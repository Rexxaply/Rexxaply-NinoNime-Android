package com.ninonime.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeCache
import com.ninonime.app.ui.common.LocalAnimScope
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.theme.Nn

/** id anime yang sedang terbuka di panel kanan, supaya barisnya di Jadwal disorot. */
val LocalPaneSel = androidx.compose.runtime.compositionLocalOf<Int?> { null }

/** Anime yang sedang dibuka di panel kanan; diingat selama aplikasi hidup (ikut bertahan saat layar diputar / pindah tab). */
private object PaneStore { var sel by mutableStateOf<Anime?>(null) }

/** Layar lebar sungguhan (tablet miring, lipat terbuka): lebar ≥ 840dp DAN tinggi ≥ 480dp. HP miring (tinggi ±360dp) tidak termasuk. */
fun isWideWindow(widthDp: Int, heightDp: Int) = widthDp >= 840 && heightDp >= 480

/** Dua panel: Jadwal di kiri, Info anime di kanan. Mengetuk anime di kiri (atau anime terkait di kanan) mengganti panel kanan tanpa pindah halaman. */
@Composable
fun JadwalTwoPane() {
    val sel = PaneStore.sel
    val pick: (Anime, String) -> Unit = { a, _ -> AnimeCache.put(a); PaneStore.sel = AnimeCache.get(a.id) ?: a }
    BackHandler(enabled = sel != null) { PaneStore.sel = null }
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(0.42f).fillMaxHeight()) {
            CompositionLocalProvider(LocalOpenAnime provides pick, LocalPaneSel provides sel?.id) { JadwalScreen() }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(Nn.Line))
        Box(Modifier.weight(0.58f).fillMaxHeight()) {
            if (sel == null) Text(
                "Pilih anime di jadwal untuk melihat detailnya di sini.", color = Nn.Mu, fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(40.dp),
            ) else key(sel.id) {
                // tanpa animasi sampul terbang antar panel (tidak ada pasangan kartu di kiri)
                CompositionLocalProvider(LocalAnimScope provides null, LocalOpenAnime provides pick) {
                    DetailScreen(sel.id, "pane", sel.category, sel.sourceId, onBack = { PaneStore.sel = null })
                }
            }
        }
    }
}
