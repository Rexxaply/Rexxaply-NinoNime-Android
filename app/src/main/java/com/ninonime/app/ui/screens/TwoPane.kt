package com.ninonime.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeCache
import com.ninonime.app.ui.common.LocalAnimScope
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.theme.Nn

/** id anime yang sedang terbuka di panel kanan, supaya kartunya/barisnya di daftar kiri bisa disorot. */
val LocalPaneSel = compositionLocalOf<Int?> { null }

/** Lebar ruang isi (dp) tempat sebuah layar digambar; di panel kiri lebih sempit dari layar. Dipakai hitungan kolom grid. */
val LocalContentWidth = compositionLocalOf<Int?> { null }

/** Anime yang terbuka di panel kanan, per tab (route); diingat selama aplikasi hidup, ikut bertahan saat layar diputar / pindah tab. */
private object PaneStore { val sel = mutableStateMapOf<String, Anime>() }

/** Layar lebar sungguhan (tablet miring, lipat terbuka): lebar ≥ 840dp DAN tinggi ≥ 480dp. HP miring (tinggi ±360dp) tidak termasuk. */
fun isWideWindow(widthDp: Int, heightDp: Int) = widthDp >= 840 && heightDp >= 480

@Composable
fun isWideWindow(): Boolean { val c = LocalConfiguration.current; return isWideWindow(c.screenWidthDp, c.screenHeightDp) }

/** Panel kanan tab [route] sedang terbuka (dan layarnya cukup lebar untuk dua panel). */
@Composable
fun paneOpen(route: String?) = route != null && isWideWindow() && PaneStore.sel[route] != null

/**
 * Dua panel untuk tab [route] di layar lebar: tab tampil satu halaman penuh; mengetuk anime membelahnya (daftar kiri, Info anime kanan)
 * dengan geseran halus, dan kembali menutup panel kanan. Di layar sempit / HP tidak ada yang berubah: anime dibuka sebagai halaman penuh.
 * Susunan komposisi selalu sama (Row → isi tab), jadi gulir & state tab tidak hilang saat layar diputar atau panel dibuka/ditutup.
 */
@Composable
fun TwoPane(route: String, content: @Composable () -> Unit) {
    val wide = isWideWindow()
    val sel = if (wide) PaneStore.sel[route] else null
    var last by remember { mutableStateOf(sel) }
    if (sel != null) last = sel
    val outer = LocalOpenAnime.current
    val pick: (Anime, String) -> Unit = remember(route) { { a, _ -> AnimeCache.put(a); PaneStore.sel[route] = AnimeCache.get(a.id) ?: a } }
    BackHandler(enabled = sel != null) { PaneStore.sel.remove(route) }
    // Panel kanan meluncur masuk/keluar seperti halaman Info (hanya translasi, murah); lebar daftar kiri berganti SEKALI (tidak dianimasikan),
    // karena menganimasikan lebar membuat grid besar disusun ulang tiap frame dan terasa macet.
    val slide by animateFloatAsState(if (sel == null) 0f else 1f, tween(320, easing = PaneEase), label = "paneSlide")
    val split = sel != null || slide > 0.01f
    Row(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(if (split) 0.42f else 1f).fillMaxHeight()) {
            CompositionLocalProvider(
                LocalOpenAnime provides (if (wide) pick else outer),
                LocalPaneSel provides sel?.id,
                LocalContentWidth provides maxWidth.value.toInt(),
            ) { content() }
        }
        if (split) Box(
            Modifier.weight(0.58f).fillMaxHeight().clipToBounds()
                .graphicsLayer { translationX = (1f - slide) * size.width; alpha = (slide * 3f).coerceIn(0f, 1f) }
                .background(Nn.Bg),
        ) {
            Box(Modifier.width(1.dp).fillMaxHeight().background(Nn.Line))
            last?.let { cur ->
                key(cur.id) {
                    // tanpa animasi sampul terbang antar panel; anime terkait / sebutan di komentar ikut terbuka di panel ini
                    CompositionLocalProvider(LocalAnimScope provides null, LocalOpenAnime provides pick, LocalContentWidth provides null) {
                        DetailScreen(cur.id, "pane", cur.category, cur.sourceId, onBack = { PaneStore.sel.remove(route) })
                    }
                }
            }
        }
    }
}

private val PaneEase = androidx.compose.animation.core.CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
