package com.ninonime.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.delay

/**
 * Pemilih Koleksi / Riwayat: pil merah yang meluncur ke tab terpilih (menyala dengan cahaya lembut), warna teks beralih halus.
 * Dua panel (Koleksi, Riwayat) sama-sama hidup: isi berganti dengan geser + pudar searah tab.
 */
@Composable
internal fun FavTabs(tab: Int, labels: List<String>, onTab: (Int) -> Unit, modifier: Modifier = Modifier) {
    val pos by animateFloatAsState(tab.toFloat(), spring(dampingRatio = .72f, stiffness = Spring.StiffnessMediumLow), label = "tabX")
    Row(
        modifier.clip(RoundedCornerShape(16.dp)).background(Nn.S1).padding(4.dp).drawBehind {
            val w = size.width / labels.size; val r = 12.dp.toPx()
            drawRoundRect(Nn.Red.copy(alpha = .28f), Offset(w * pos - 5.dp.toPx(), -5.dp.toPx()), Size(w + 10.dp.toPx(), size.height + 10.dp.toPx()), CornerRadius(r + 5.dp.toPx()))   // cahaya lembut
            drawRoundRect(Nn.Red, Offset(w * pos, 0f), Size(w, size.height), CornerRadius(r))
        },
    ) {
        labels.forEachIndexed { i, label ->
            val c by animateColorAsState(if (tab == i) Color.White else Nn.Mu, tween(220), label = "tabC")
            val sc by animateFloatAsState(if (tab == i) 1f else .94f, spring(stiffness = Spring.StiffnessMedium), label = "tabS")
            Text(
                label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).graphicsLayer { scaleX = sc; scaleY = sc }.clip(RoundedCornerShape(12.dp)).clickable { onTab(i) }.padding(vertical = 9.dp),
            )
        }
    }
}

/** Ganti panel dengan geser mendatar + pudar; arah mengikuti urutan tab. */
@Composable
internal fun FavPanels(tab: Int, content: @Composable (Int) -> Unit) {
    AnimatedContent(
        targetState = tab, label = "favPanel",
        transitionSpec = {
            val dir = if (targetState > initialState) 1 else -1
            (fadeIn(tween(260)) + slideInHorizontally(tween(300)) { it / 5 * dir }) togetherWith (fadeOut(tween(160)) + slideOutHorizontally(tween(260)) { -it / 6 * dir })
        },
    ) { content(it) }
}

/** Muncul berurutan: pudar + naik sedikit, tertunda menurut [index] (maks ~0,3 dtk), sekali saat baris pertama tampil. */
@Composable
internal fun Modifier.appear(index: Int): Modifier {
    var on by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay((index.coerceAtMost(8) * 45).toLong()); on = true }
    val a by animateFloatAsState(if (on) 1f else 0f, tween(340), label = "ap")
    return this.graphicsLayer { alpha = a; translationY = (1f - a) * 22.dp.toPx() }
}

/** Menciut halus saat ditekan. */
@Composable
internal fun Modifier.pressScale(source: MutableInteractionSource, to: Float = .97f): Modifier {
    val p by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (p) to else 1f, spring(dampingRatio = .6f, stiffness = Spring.StiffnessMedium), label = "pr")
    return this.graphicsLayer { scaleX = s; scaleY = s }
}
