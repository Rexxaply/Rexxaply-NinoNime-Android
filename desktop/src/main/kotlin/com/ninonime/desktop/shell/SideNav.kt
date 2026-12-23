package com.ninonime.desktop.shell

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.layout.Metrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.nav.Tab
import com.ninonime.desktop.theme.Art
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import kotlinx.coroutines.delay

/**
 * Menu samping setinggi jendela. Di jendela lebar selalu terbuka; di jendela sedang dan kecil tinggal ikon, lalu melebar di atas halaman
 * begitu didekati kursor, jadi isi halamannya tidak ikut bergeser.
 */
@Composable
fun SideNav(modifier: Modifier = Modifier) {
    val m = LocalMetrics.current
    val nav = LocalNavigator.current
    val src = remember { MutableInteractionSource() }
    val near = src.hovered()
    var wide by remember { mutableStateOf(false) }
    // sedikit jeda supaya tidak terbuka hanya karena kursor lewat
    LaunchedEffect(near) { if (near) { delay(110); wide = true } else { delay(160); wide = false } }
    val open by animateFloatAsState(if (!m.sideFloats || wide) 1f else 0f, spring(dampingRatio = .85f, stiffness = 330f))
    val side = (m.sideNav - 48f) / 2
    Column(
        modifier.fillMaxHeight().width((m.sideNav + (Metrics.SIDE_FULL - m.sideNav) * open).dp).hoverable(src)
            .drawWithContent {
                if (m.sideFloats) {
                    val soft = 26.dp.toPx()
                    drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = .5f * open), Color.Transparent), size.width, size.width + soft), Offset(size.width, 0f), Size(soft, size.height))
                    drawRect(androidx.compose.ui.graphics.lerp(Nn.Bg, Color(0xFF111826), open))
                }
                clipRect { this@drawWithContent.drawContent() }
            }
            .verticalScroll(rememberScrollState()).padding(horizontal = (if (m.sideFloats) side else 14f).dp).padding(top = 14.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Brand({ open }) { nav.open(Tab.HOME) }
        NavList(nav.tab.takeIf { nav.stack.first() == it.route && !nav.inComics && nav.stack.none { r -> r is Route.Browse } }, if (m.sideFloats) side else 14f, { open }) { nav.open(it) }
        ComicDoor { open }
        QuickList { open }
    }
}

/** Lambang N saat menu tertutup, logo lengkap saat terbuka. */
@Composable
private fun Brand(open: () -> Float, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Box(Modifier.fillMaxWidth().height(44.dp).press(src, RoundedCornerShape(14.dp), onClick = onClick), Alignment.CenterStart) {
        Image(Art.icon, null, Modifier.padding(start = 6.dp).size(36.dp).graphicsLayer { alpha = 1 - open(); scaleX = 1 - .3f * open(); scaleY = scaleX })
        Image(Art.logo, "NinoNime, ke Beranda", Modifier.wrapContentWidth(Alignment.Start, unbounded = true).padding(start = 8.dp).height(32.dp).graphicsLayer { alpha = open(); translationX = (1 - open()) * -18.dp.toPx() })
    }
}
