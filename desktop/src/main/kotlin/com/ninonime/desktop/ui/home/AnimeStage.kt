package com.ninonime.desktop.ui.home

import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.fmtScore
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.layout.StageLayout
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Arrow
import com.ninonime.desktop.ui.common.Badge
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.PlayMark
import com.ninonime.desktop.ui.common.PosterText
import com.ninonime.desktop.ui.common.SoftBackdrop
import com.ninonime.desktop.ui.common.coverOf
import com.ninonime.desktop.ui.common.grabX
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.common.settle
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Cahaya sampul memudar ke atas dan bawah, jadi menyatu dengan cahaya halamannya. */
private val LIGHT = Brush.verticalGradient(0f to Color.Transparent, .25f to Color.Black.copy(alpha = .62f), .65f to Color.Black.copy(alpha = .5f), 1f to Color.Transparent)

/**
 * Panggung Anime, sama dengan di HP dan tablet: poster depan besar dan bersih dengan ceritanya di samping, poster berikutnya lebih kecil di kanan.
 * Digeser atau dipindah dengan panah, poster kecil tumbuh menggantikan yang di depan.
 */
@Composable
fun AnimeStage(items: List<Anime>, onPlay: (Anime) -> Unit, onOpen: (Anime) -> Unit) {
    val m = LocalMetrics.current
    val l = remember(m) { StageLayout(m) }
    if (!l.fits || items.size < 3) { PosterRow("Anime", items, onOpen); return }
    val pager = rememberPagerState { items.size }
    val scope = rememberCoroutineScope()
    val step = with(LocalDensity.current) { (l.poster + l.gap).dp.toPx() }
    val glide = remember(pager, scope, step) { StageGlide(pager, scope, step) }
    // jarak poster [p] dari depan: 0 = di depan, 1 = tepat di sebelah kanannya
    fun far(p: Int) = (p - pager.currentPage) - pager.currentPageOffsetFraction
    val front = items[pager.currentPage.coerceIn(items.indices)]
    val src = remember { MutableInteractionSource() }
    val near = src.hovered()
    Box(Modifier.fillMaxWidth().hoverable(src)) {
        Box(Modifier.matchParentSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent { drawContent(); drawRect(LIGHT, blendMode = BlendMode.DstIn) }) {
            for (p in (pager.currentPage - 1)..(pager.currentPage + 1)) if (p in items.indices) key(items[p].id) {
                SoftBackdrop(coverOf(items[p]), Modifier.matchParentSize().graphicsLayer { alpha = (1f - abs(far(p))).coerceIn(0f, 1f) })
            }
        }
        HorizontalPager(
            pager, Modifier.fillMaxWidth().padding(vertical = 14.dp).grabX(glide, glide::hold, glide::move, glide::release),
            contentPadding = PaddingValues(start = m.pad.dp, end = (m.content - m.pad - l.poster).coerceAtLeast(0f).dp),
            pageSize = PageSize.Fixed(l.poster.dp), pageSpacing = l.gap.dp, beyondViewportPageCount = 1, key = { "${items.getOrNull(it)?.id}_$it" },
        ) { p ->
            Box(Modifier.fillMaxWidth().height(l.height.dp).graphicsLayer {
                val d = far(p)
                val k = 1f - (1f - StageLayout.SMALL) * d.coerceIn(0f, 1f)
                scaleX = k; scaleY = k; transformOrigin = TransformOrigin(0f, 1f)
                // memberi tempat untuk keterangan, dan jarak antar poster kecil tetap rapat
                translationX = (l.panel + 2 * l.gap).dp.toPx() * d.coerceIn(0f, 1f) - (d - 1f).coerceAtLeast(0f) * (1f - StageLayout.SMALL) * size.width
            }) { StagePoster(items[p], l, { far(p).coerceIn(0f, 1f) }) { onOpen(items[p]) } }
        }
        // poster yang bergeser melewati tempat ini, jadi tulisannya sudah hilang sebelum tersusul
        StageText(front, l, Modifier.padding(start = (m.pad + l.poster + 2 * l.gap).dp, top = 14.dp).graphicsLayer { alpha = (1f - 5f * abs(pager.currentPageOffsetFraction)).coerceIn(0f, 1f) }, { onPlay(front) }) { onOpen(front) }
        Arrow(near && pager.currentPage > 0, "back", "Anime sebelumnya", Alignment.CenterStart) { glide.jump(-1) }
        Arrow(near && pager.currentPage < items.size - 1, "chev", "Anime berikutnya", Alignment.CenterEnd) { glide.jump(1) }
    }
}

/** [away] = 1 saat posternya masih kecil; lencananya hilang di depan karena keterangannya sudah ada di samping. */
@Composable
private fun BoxScope.StagePoster(a: Anime, l: StageLayout, away: () -> Float, onClick: () -> Unit) {
    val shape = RoundedCornerShape((LocalMetrics.current.radius * 1.2f).dp)
    val src = remember { MutableInteractionSource() }
    Box(Modifier.matchParentSize().press(src, shape, onClick = onClick).background(Nn.S2)) {
        Cover(coverOf(a), a.title, l.poster, Modifier.fillMaxSize())
        PlayMark(src.hovered())
        val badge = PosterText.badge(a)
        if (badge.isNotEmpty()) Badge(badge, Modifier.align(Alignment.TopStart).padding(9.dp).graphicsLayer { alpha = away() })
        Box(Modifier.matchParentSize().border(1.dp, Color.White.copy(alpha = .12f), shape))
    }
}

@Composable
private fun StageText(a: Anime, l: StageLayout, modifier: Modifier, onPlay: () -> Unit, onOpen: () -> Unit) {
    val m = LocalMetrics.current
    Column(modifier.width(l.panel.dp).height(l.height.dp).padding(vertical = 8.dp), Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(9.dp)) {
            Text(a.title, fontSize = (m.h2 * 1.25f).sp, lineHeight = (m.h2 * 1.5f).sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOf(episodeText(a), fmtScore(a.score).let { if (it.isEmpty()) "" else "★ $it" }).filter { it.isNotEmpty() }.joinToString("  ·  "), fontSize = m.small.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, maxLines = 1)
            if (a.genres.isNotEmpty()) Text(a.genres.take(4).joinToString(", "), fontSize = m.small.sp, fontWeight = FontWeight.Bold, color = Nn.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (a.synopsis.isNotBlank()) Text(a.synopsis, Modifier.weight(1f, fill = false), fontSize = m.small.sp, lineHeight = (m.small * 1.6f).sp, color = Nn.Soft, maxLines = 6, overflow = TextOverflow.Ellipsis)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val src = remember { MutableInteractionSource() }
            Row(
                Modifier.height(m.button.dp).press(src, RoundedCornerShape(14.dp), onClick = onPlay).background(if (src.hovered()) Color(0xFFDDE2EA) else Color.White).padding(horizontal = 24.dp),
                Arrangement.spacedBy(9.dp), Alignment.CenterVertically,
            ) { Ic("play", size = 18.dp, tint = Nn.Bg); Text("Tonton", color = Nn.Bg, fontSize = m.text.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
            GhostButton("Info", onClick = onOpen)
        }
    }
}

/** Geser, lempar, dan berhenti dengan satu poster tepat di depan. */
private class StageGlide(private val pager: PagerState, private val scope: CoroutineScope, private val step: Float) {
    private var job: Job? = null
    private val at get() = (pager.currentPage + pager.currentPageOffsetFraction) * step

    fun hold() { job?.cancel() }
    fun move(dx: Float) { pager.dispatchRawDelta(-dx) }
    fun release(speed: Float) = glide(settle(at, speed, step, pager.pageCount))
    fun jump(posters: Int) = glide(settle(at + posters * step, 0f, step, pager.pageCount))

    private fun glide(to: Float) { job?.cancel(); job = scope.launch { pager.animateScrollToPage((to / step).roundToInt(), animationSpec = spring(dampingRatio = 1f, stiffness = 110f)) } }
}
