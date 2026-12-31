package com.ninonime.app.ui.komik

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.ui.screens.Crown
import com.ninonime.app.ui.theme.Nn
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private class RankStyle(val rc: Color, val rg: Color, val rt: Color, val a: Color, val b: Color)
private val RANKS = listOf(
    RankStyle(Color(0xFFF2B33D), Color(0x73F2B33D), Color(0xFF2A1600), Color(0xFFFFE9A3), Color(0xFFB9771A)),   // emas
    RankStyle(Color(0xFFC9D0DC), Color(0x52C9D0DC), Color(0xFF2B3140), Color.White, Color(0xFF7E8798)),          // perak
    RankStyle(Color(0xFFD08A4E), Color(0x5CD08A4E), Color(0xFF2A1200), Color(0xFFFFD3A8), Color(0xFF8C4F22)),    // perunggu
)
private val SLIDE = tween<Float>(650, easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f))

/**
 * Top 10 populer (Ninokuu .cf coverflow): carousel snap-tengah berputar tanpa ujung. Kartu tengah besar & menyala warna peringkat,
 * kiri-kanan mengecil & meredup; peringkat kiri atas, skor kanan atas, judul + 5 bintang di bawah, mahkota emas di peringkat 1.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KomikTop10(list: List<KomikItem>, onOpen: (KomikItem) -> Unit) {
    val n = list.size
    if (n == 0) return
    val loop = n >= 4
    BoxWithConstraints(Modifier.fillMaxWidth().layout { m, c ->
        // selebar layar walau induknya ber-padding 20dp
        val extra = 40.dp.roundToPx()
        val p = m.measure(c.copy(minWidth = c.maxWidth + extra, maxWidth = c.maxWidth + extra))
        layout(c.maxWidth, p.height) { p.place(-extra / 2, 0) }
    }) {
        val cw = min(maxWidth * 0.6f, 236.dp)
        val pad = (maxWidth - cw) / 2
        val pager = rememberPagerState(initialPage = if (loop) n * 500 else 0) { if (loop) n * 1000 else n }
        val scope = rememberCoroutineScope()
        val dragging by pager.interactionSource.collectIsDraggedAsState()
        val dr by rememberUpdatedState(dragging)
        if (loop) LaunchedEffect(pager) {
            while (true) { delay(3800); if (!dr && !pager.isScrollInProgress) pager.animateScrollToPage(pager.currentPage + 1, animationSpec = SLIDE) }
        }
        HorizontalPager(pager, contentPadding = PaddingValues(horizontal = pad), pageSize = PageSize.Fixed(cw), pageSpacing = 10.dp, beyondViewportPageCount = 1) { page ->
            val rank = page % n
            TopCard(page, rank, list[rank], cw, { (page - pager.currentPage) - pager.currentPageOffsetFraction }) {
                if (page != pager.currentPage) scope.launch { pager.animateScrollToPage(page, animationSpec = SLIDE) } else onOpen(list[rank])
            }
        }
    }
}

@Composable
private fun TopCard(page: Int, rank: Int, it: KomikItem, cw: Dp, dist: () -> Float, onTap: () -> Unit) {
    val fa by remember(page) { derivedStateOf { (1f - abs(dist())).coerceIn(0f, 1f) } }
    val rs = RANKS.getOrNull(rank)
    val rc = rs?.rc ?: Color(0x80FFFFFF)
    val rg = rs?.rg ?: Color(0x1FFFFFFF)
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier.width(cw).padding(top = 34.dp, bottom = 26.dp)
            .graphicsLayer {
                val d = dist().coerceIn(-1.6f, 1.6f)
                val m = kotlin.math.min(1f, abs(d))
                val sc = 1f - m * 0.15f
                scaleX = sc; scaleY = sc; alpha = 1f - m * 0.45f
                // coverflow 3D: kartu samping sedikit berputar menghadap tengah (perspektif halus) dan agak turun
                rotationY = -d * 14f
                cameraDistance = 14f * density
                translationY = m * 6.dp.toPx()
                transformOrigin = TransformOrigin(0.5f, 0.6f)
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTap),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(2f / 2.85f)
                .drawBehind {
                    val k = rg.alpha * fa
                    if (k > 0.01f) { glow(rg, k, 26.dp.toPx(), 10.dp.toPx(), 22.dp.toPx()); glow(rg, k, 18.dp.toPx(), 0f, 22.dp.toPx()) }
                }
                .bookCover(it.src, it.id, 22.dp) { m -> KomikCover(it.cover, it.src, it.title, m, w = 600) }
                .clip(shape).background(Nn.S1).border(2.dp, rc.copy(alpha = rc.alpha * fa), shape),
        ) {
            // parallax: sampul diperbesar sedikit dan bergeser berlawanan arah geser (seperti carousel 10 Hot Anime)
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val stepPx = constraints.maxWidth.toFloat()
                KomikCover(it.cover, it.src, it.title, Modifier.fillMaxSize().graphicsLayer {
                    translationX = -dist().coerceIn(-1.3f, 1.3f) * 0.08f * stepPx
                    scaleX = 1.18f; scaleY = 1.18f
                }, w = 600)
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x47000000), 0.26f to Color.Transparent, 0.46f to Color.Transparent, 0.76f to Color(0xC705080E), 1f to Color(0xF005080E))))
            Box(
                Modifier.align(Alignment.TopStart).padding(10.dp).size(30.dp).clip(RoundedCornerShape(9.dp))
                    .then(if (rs != null) Modifier.background(Brush.linearGradient(listOf(rs.a, rs.rc, rs.b))) else Modifier.background(Color(0xC70C0D12)).border(1.dp, Color(0x29FFFFFF), RoundedCornerShape(9.dp))),
                contentAlignment = Alignment.Center,
            ) { Text("${rank + 1}", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = rs?.rt ?: Color.White, maxLines = 1, softWrap = false) }
            ScoreTag(it.score, it.src, Modifier.align(Alignment.TopEnd).padding(10.dp))
            Column(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 14.dp, bottom = 13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(it.title, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val sc = scoreText(it.score, it.src).replace(',', '.').toDoubleOrNull() ?: 0.0
                if (sc > 0) {
                    val p = ((sc * 10).roundToInt().coerceIn(0, 100)) / 100f
                    val dim = Color(0x47FFFFFF)
                    Text("★★★★★", style = TextStyle(brush = Brush.horizontalGradient(0f to Nn.Gold, p to Nn.Gold, p to dim, 1f to dim), fontSize = 14.sp, letterSpacing = 1.sp))
                } else Text(typeName(it.type).ifEmpty { srcName(it.src) }, fontSize = 12.sp, color = Color(0xB3FFFFFF))
            }
        }
        if (rank == 0) Crown(Modifier.align(Alignment.TopCenter).layout { m, c -> val p = m.measure(c); layout(p.width, p.height) { p.place(0, -27.dp.roundToPx()) } }.graphicsLayer { alpha = fa })
    }
}

/** box-shadow CSS `0 [dy] [blur] color` (sama dengan kartu 10 Hot Anime). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.glow(color: Color, alpha: Float, blur: Float, dy: Float, corner: Float) {
    val steps = 8
    var prev = 0f
    for (n in steps downTo 0) {
        val e = blur * n / steps
        val c = alpha / (1f + exp(1.702f * e / (blur / 2f)))
        val a = (1f - (1f - c) / (1f - prev)).coerceIn(0f, 1f)
        prev = c
        drawRoundRect(color.copy(alpha = a), topLeft = Offset(-e, -e + dy), size = Size(size.width + 2 * e, size.height + 2 * e), cornerRadius = CornerRadius(corner + e))
    }
}
