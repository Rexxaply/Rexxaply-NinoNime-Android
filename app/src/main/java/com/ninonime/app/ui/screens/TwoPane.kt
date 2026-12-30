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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.Alignment
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeCache
import com.ninonime.app.ui.common.LocalAnimScope
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.theme.Nn

/** id anime yang sedang terbuka di panel kanan, supaya kartunya/barisnya di daftar bisa disorot. */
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
    // halaman yang bisa ditinggalkan (Lihat semua): panel tertutup lagi saat keluar, tidak langsung terbuka di kunjungan berikutnya
    // (Lihat semua dan genre memakai kunci per kunjungan, jadi panelnya boleh bertahan: kembali dari genre di Info pulang ke Info yang sama)
    if (route == "mature") androidx.compose.runtime.DisposableEffect(route) { onDispose { PaneStore.sel.remove(route) } }
    BackHandler(enabled = sel != null) { PaneStore.sel.remove(route) }
    // Panel kanan MENUTUP sisi kanan layar dan meluncur masuk/keluar seperti halaman Info (hanya translasi + pudar, murah).
    // Isi tab di belakangnya tidak pernah berubah lebar, jadi tidak ada penyusunan ulang grid selama animasi (penyebab macet sebelumnya).
    val slide by animateFloatAsState(if (sel == null) 0f else 1f, tween(340, easing = PaneEase), label = "paneSlide")
    val show = sel != null || slide > 0.01f
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalOpenAnime provides (if (wide) pick else outer), LocalPaneSel provides sel?.id) { content() }
        if (show) {
            // peredup tipis di sisi kiri yang tidak tertutup: memberi tahu fokus pindah ke panel, mengetuknya = menutup panel
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = slide }.background(Color(0x66000000))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { PaneStore.sel.remove(route) },
            )
            BoxWithConstraints(Modifier.fillMaxSize()) {
                Box(
                    Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(maxWidth * 0.58f)
                        .graphicsLayer { translationX = (1f - slide) * size.width }
                        .shadow(24.dp, RectangleShape, ambientColor = Color.Black, spotColor = Color.Black)
                        .background(Nn.Bg).pointerInput(Unit) {}.clipToBounds(),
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
    }
}

private val PaneEase = androidx.compose.animation.core.CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
