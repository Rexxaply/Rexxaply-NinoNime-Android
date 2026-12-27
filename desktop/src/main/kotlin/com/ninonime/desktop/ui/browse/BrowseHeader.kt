package com.ninonime.desktop.ui.browse

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.theme.Look
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.BackPill
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.PointerParallax
import com.ninonime.desktop.ui.common.coverOf
import com.ninonime.desktop.ui.common.rememberPointerParallax
import com.ninonime.desktop.ui.common.trackPointer
import kotlin.math.abs

/** Kepala halaman berwarna khas jenisnya, dengan kipas sampul yang mekar saat datanya datang dan ikut bergerak dengan kursor. */
@Composable
fun BrowseHeader(look: Look, items: List<Anime>, ornament: String = "series") {
    val m = LocalMetrics.current
    val h = if (m.compact) 210f else (m.content * .2f).coerceIn(220f, 380f)
    val pointer = rememberPointerParallax()
    Box(Modifier.fillMaxWidth().height(h.dp).clipToBounds().trackPointer(pointer).background(Brush.linearGradient(listOf(look.accent.copy(alpha = .30f), look.accent.copy(alpha = .10f), Color.Transparent)))) {
        HeaderOrnament(ornament, look.accent, pointer, Modifier.fillMaxSize())
        if (!m.compact) Fan(items, h, pointer)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.5f to Color.Transparent, 1f to Nn.Bg)))
        if (LocalNavigator.current.stack.size > 1) BackPill(Modifier.padding(start = m.pad.dp, top = 12.dp))
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = m.pad.dp).padding(bottom = 18.dp).fillMaxWidth(if (m.compact) 1f else .52f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val size = (m.h2 * 1.75f).coerceAtMost(58f)
            Text(look.title, fontSize = size.sp, lineHeight = (size * 1.12f).sp, letterSpacing = (-.5).sp, fontWeight = FontWeight.Bold, maxLines = 2)
            if (look.text.isNotEmpty()) Text(look.text, fontSize = m.text.sp, lineHeight = (m.text * 1.5f).sp, color = Nn.Soft)
        }
    }
}

@Composable
private fun BoxScope.Fan(items: List<Anime>, h: Float, pointer: PointerParallax) {
    val m = LocalMetrics.current
    val list = items.take(5)
    val coverH = h * .72f; val coverW = coverH * 2 / 3
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(list.isNotEmpty()) { open = list.isNotEmpty() }
    Box(Modifier.align(Alignment.CenterEnd).padding(end = (m.pad + coverW * 1.2f).dp).size(coverW.dp, coverH.dp)) {
        list.forEachIndexed { i, a ->
            key(a.id) {
                val spread by animateFloatAsState(if (open) i - (list.size - 1) / 2f else 0f, spring(dampingRatio = .62f, stiffness = 90f))
                Box(Modifier.fillMaxSize().graphicsLayer {
                    val p = pointer.now; val near = 1f - i * .12f
                    translationX = (spread * coverW * .5f).dp.toPx() + 14.dp.toPx() * p.x * near
                    translationY = (abs(spread) * coverH * .045f).dp.toPx() + 8.dp.toPx() * p.y * near
                    rotationZ = spread * 7f; shadowElevation = 8.dp.toPx(); shape = RoundedCornerShape(16.dp)
                }.clip(RoundedCornerShape(16.dp))) { Cover(coverOf(a), null, coverW, Modifier.fillMaxSize()) }
            }
        }
    }
}
