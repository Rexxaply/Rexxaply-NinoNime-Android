package com.ninonime.desktop.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.CoverImage
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.MovingCover
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.common.rememberImage
import com.ninonime.desktop.ui.common.tilt

/** Banner selebar panel, lalu sampul-sampulnya berjajar. Diklik untuk melihatnya besar. */
@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.galleryTab(more: DetailMore, pane: DetailPane, onView: (String) -> Unit, onRetry: () -> Unit) {
    if (pieceState("galeri", more.covers, "Belum ada gambar untuk judul ini.", more.covers.items.isEmpty(), pane, onRetry)) return
    val (wide, tall) = more.covers.items.partition(CoverImage::wide)
    item("galeri") {
        pane.Room {
            val m = LocalMetrics.current
            Column(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp), Arrangement.spacedBy((m.gap * 1.3f).dp)) {
                wide.forEach { c -> Frame(c.url, Modifier.fillMaxWidth().aspectRatio(3.6f), onView) { MovingCover(c.url, 1200f, false, Modifier.fillMaxSize()) } }
                FlowRow(horizontalArrangement = Arrangement.spacedBy((m.gap * 1.3f).dp), verticalArrangement = Arrangement.spacedBy((m.gap * 1.3f).dp)) {
                    tall.forEach { c -> Frame(c.url, Modifier.width((m.posters.width * 1.5f).dp).aspectRatio(2f / 3f), onView) { Cover(c.url, null, m.posters.width * 1.5f, Modifier.fillMaxSize()) } }
                }
            }
        }
    }
}

@Composable
private fun Frame(url: String, modifier: Modifier, onView: (String) -> Unit, art: @Composable () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape((LocalMetrics.current.radius * 1.1f).dp)
    Box(modifier.press(src, shape) { onView(url) }) { Box(Modifier.fillMaxSize().tilt(shape, 3f)) { art() } }
}

/** Gambar memenuhi halaman; klik di mana saja, Kembali, atau Esc menutupnya. */
@Composable
internal fun BigPicture(url: String, onClose: () -> Unit) {
    val nav = LocalNavigator.current
    DisposableEffect(nav) { nav.over = onClose; onDispose { nav.over = null } }
    val src = remember { MutableInteractionSource() }
    val img by rememberImage(url, 1600f)
    Box(Modifier.fillMaxSize().press(src, RectangleShape, onClick = onClose).background(Nn.Bg.copy(alpha = .94f)), Alignment.Center) {
        img?.let { androidx.compose.foundation.Image(it, "Gambar", Modifier.fillMaxSize().padding(28.dp), contentScale = ContentScale.Fit) }
        IconBtn("x", "Tutup gambar", Modifier.align(Alignment.TopEnd).padding(18.dp), onClick = onClose)
    }
}
