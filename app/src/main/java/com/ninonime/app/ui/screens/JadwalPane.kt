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
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clipToBounds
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
internal object PaneStore { var sel by mutableStateOf<Anime?>(null) }

/** Layar lebar sungguhan (tablet miring, lipat terbuka): lebar ≥ 840dp DAN tinggi ≥ 480dp. HP miring (tinggi ±360dp) tidak termasuk. */
fun isWideWindow(widthDp: Int, heightDp: Int) = widthDp >= 840 && heightDp >= 480

fun paneOpen() = PaneStore.sel != null

/**
 * Jadwal tampil satu halaman penuh; mengetuk judul membelahnya jadi dua panel (daftar kiri, Info anime kanan) dengan geseran halus,
 * dan kembali menutup panel kanan. JadwalScreen tetap di posisi komposisi yang sama, jadi gulir & pilihan harinya tidak hilang.
 */
@Composable
fun JadwalTwoPane() {
    val sel = PaneStore.sel
    var last by remember { mutableStateOf(sel) }
    if (sel != null) last = sel
    val pick: (Anime, String) -> Unit = { a, _ -> AnimeCache.put(a); PaneStore.sel = AnimeCache.get(a.id) ?: a }
    BackHandler(enabled = sel != null) { PaneStore.sel = null }
    val frac by androidx.compose.animation.core.animateFloatAsState(if (sel == null) 1f else 0.42f, androidx.compose.animation.core.tween(320), label = "paneFrac")
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(frac).fillMaxHeight()) {
            CompositionLocalProvider(LocalOpenAnime provides pick, LocalPaneSel provides sel?.id) { JadwalScreen() }
        }
        if (frac < 0.995f) {
            Box(Modifier.width(1.dp).fillMaxHeight().background(Nn.Line))
            Box(Modifier.weight(1f - frac).fillMaxHeight().clipToBounds()) {
                last?.let { cur ->
                    key(cur.id) {
                        // tanpa animasi sampul terbang antar panel (tidak ada pasangan kartu di kiri)
                        CompositionLocalProvider(LocalAnimScope provides null, LocalOpenAnime provides pick) {
                            DetailScreen(cur.id, "pane", cur.category, cur.sourceId, onBack = { PaneStore.sel = null })
                        }
                    }
                }
            }
        }
    }
}
