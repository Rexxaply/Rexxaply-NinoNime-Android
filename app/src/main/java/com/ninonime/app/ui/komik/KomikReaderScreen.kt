@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.ninonime.app.ui.komik

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.ninonime.app.data.komik.ChapterRoom
import com.ninonime.app.data.komik.ChapterSocial
import com.ninonime.app.data.komik.ComicLink
import com.ninonime.app.data.komik.KOMIK_OPEN_IDS
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikDetail
import com.ninonime.app.data.komik.KomikError
import com.ninonime.app.data.komik.KomikImg
import com.ninonime.app.data.komik.KomikPageSet
import com.ninonime.app.data.komik.KomikReadMarks
import com.ninonime.app.data.komik.KomikReader
import com.ninonime.app.data.komik.PageSpread
import com.ninonime.app.data.komik.ReaderGuard
import com.ninonime.app.data.komik.ReaderStrip
import com.ninonime.app.data.komik.StripPart
import com.ninonime.app.data.komik.StripRow
import com.ninonime.app.data.komik.StripSpot
import com.ninonime.app.data.komik.StripTail
import com.ninonime.app.data.komik.ZoomMath
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val Glass = Color(0xCC0B1018)

/** Sumber blur latar: gambar halaman direkam ke satu layer, lalu tiap panel kaca menggambar potongan layer itu yang diburamkan. */
private class Backdrop(val layer: GraphicsLayer) { var origin by mutableStateOf(Offset.Zero) }
private val LocalBackdrop = staticCompositionLocalOf<Backdrop?> { null }

private fun Modifier.backdropSource(b: Backdrop): Modifier = this
    .onGloballyPositioned { b.origin = it.positionInWindow() }
    .drawWithContent {
        b.layer.record { this@drawWithContent.drawContent() }
        drawLayer(b.layer)
    }

/**
 * Kaca cair: latar halaman diburamkan sungguhan (Android 12+; di bawahnya diganti kaca gelap pekat), diberi warna tipis,
 * kilau lembut di bagian atas, dan tepi yang menyala di kiri-atas / redup di kanan-bawah. Isi di belakang tidak tembus terbaca.
 */
@androidx.annotation.RequiresApi(31)
private object ReaderBlur {
    val bar: androidx.compose.ui.graphics.RenderEffect =
        android.graphics.RenderEffect.createBlurEffect(9f, 9f, android.graphics.Shader.TileMode.CLAMP).asComposeRenderEffect()
    val menu: androidx.compose.ui.graphics.RenderEffect =
        android.graphics.RenderEffect.createBlurEffect(18f, 18f, android.graphics.Shader.TileMode.CLAMP).asComposeRenderEffect()
}

/** Bilah gelap transparan dengan blur tipis (sama seperti Ninokuu PWA): tanpa kilau, tanpa tepi menyala. */
@Composable
internal fun Modifier.liquidGlass(shape: androidx.compose.ui.graphics.Shape, tint: Color = Color(0xFF0B1018), strength: Float = 1f, alpha: Float = 0f): Modifier {
    val bd = LocalBackdrop.current
    val blurOn = bd != null && android.os.Build.VERSION.SDK_INT >= 31
    val mine = rememberGraphicsLayer()
    var pos by remember { mutableStateOf(Offset.Zero) }
    return this
        .clip(shape)
        .onGloballyPositioned { pos = it.positionInWindow() }
        .drawBehind {
            if (blurOn && bd != null) {
                if (android.os.Build.VERSION.SDK_INT >= 31) mine.renderEffect = ReaderBlur.bar
                mine.record { translate(bd.origin.x - pos.x, bd.origin.y - pos.y) { drawLayer(bd.layer) } }
                drawLayer(mine)
            }
        }
        .background(tint.copy(alpha = if (alpha > 0f) alpha else if (blurOn) 0.66f else 0.88f))
}

/** Kaca kartu menu pengaturan bacaan: blur lembut sedikit tembus halaman manga (Android 12+) + fallback translucent kaca rapi. */
@Composable
private fun Modifier.menuGlassCard(shape: androidx.compose.ui.graphics.Shape): Modifier {
    val bd = LocalBackdrop.current
    val blurOn = bd != null && android.os.Build.VERSION.SDK_INT >= 31
    val mine = rememberGraphicsLayer()
    var pos by remember { mutableStateOf(Offset.Zero) }
    val fillBrush = remember(blurOn) {
        if (blurOn) {
            androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xB31B202C), Color(0xBD121620)))
        } else {
            androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xDE1B202C), Color(0xE8121620)))
        }
    }
    val edgeBrush = remember {
        androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0x42FFFFFF), Color(0x1CFFFFFF)))
    }
    return this
        .clip(shape)
        .onGloballyPositioned { pos = it.positionInWindow() }
        .drawBehind {
            if (blurOn && bd != null) {
                if (android.os.Build.VERSION.SDK_INT >= 31) mine.renderEffect = ReaderBlur.menu
                mine.record { translate(bd.origin.x - pos.x, bd.origin.y - pos.y) { drawLayer(bd.layer) } }
                drawLayer(mine)
            }
        }
        .background(fillBrush, shape)
        .border(1.dp, edgeBrush, shape)
}

/**
 * Keadaan zoom pembaca. Dipakai lewat graphicsLayer di tingkat kontainer (GPU, tanpa recomposition per frame). Transformasi berpusat di
 * tengah kontainer; hitungannya ada di [ZoomMath]. Cubit mengikuti titik tengah dua jari, skala boleh sedikit elastis di luar 1×..8×
 * lalu memantul (spring) saat jari dilepas; geser bebas dengan inersia; menarik melewati tepi = efek jeli (karet) lalu pantul spring.
 */
private class Zoom {
    var scale by mutableFloatStateOf(1f)
    var tx by mutableFloatStateOf(0f)        // offset yang sah (di dalam batas)
    var ty by mutableFloatStateOf(0f)
    var rubX by mutableFloatStateOf(0f)      // tambahan jeli di luar batas (px)
    var rubY by mutableFloatStateOf(0f)
    var kick by mutableIntStateOf(0)
    var w = 0f
    var h = 0f
    var zmax = ZoomMath.MAX_SCALE
    var ztap = ZoomMath.DOUBLE_TAP_SCALE
    var cap = 120f                           // batas tarikan jeli (px) ≈ 40 dp
    var sink: ((Float) -> Float)? = null     // meneruskan sisa geseran vertikal ke gulir daftar; mengembalikan yang tak terpakai
    var dragging = false
    private var rawScale = 1f
    private var rawX = 0f; private var rawY = 0f
    private var fvx = 0f; private var fvy = 0f
    private var vRx = 0f; private var vRy = 0f; private var vS = 0f
    val on get() = scale > 1.02f

    fun grab() { fvx = 0f; fvy = 0f; rawScale = scale }

    private fun applyOffsets(nx: Float, ny: Float) {
        tx = ZoomMath.clampOffset(nx, w, scale); ty = ZoomMath.clampOffset(ny, h, scale)
        rawX = nx; rawY = ny
    }

    /** Cubit: skala di sekitar titik [c] (titik tengah jari), geseran ikut titik tengah. */
    fun pinch(zoomChange: Float, c: Offset, pan: Offset) {
        val before = scale
        rawScale = (rawScale * zoomChange).coerceIn(ZoomMath.MIN_ELASTIC - 0.2f, zmax + 2f)
        scale = ZoomMath.elasticScale(rawScale, ZoomMath.MIN_SCALE, zmax)
        val k = scale / before
        val nx = ZoomMath.focalOffset(tx, c.x, w, k) + pan.x
        val fy = ZoomMath.clampOffset(ZoomMath.focalOffset(ty, c.y, h, k), h, scale)
        // geseran vertikal dua jari: yang muat dipakai offset, SISANYA diteruskan ke gulir daftar (tidak dibuang di batas)
        val (ny, rest) = ZoomMath.splitPan(fy, pan.y, h, scale)
        tx = ZoomMath.clampOffset(nx, w, scale); ty = ny
        if (rest != 0f) sink?.invoke(rest)
        rawX = tx; rawY = ty; rubX = 0f; rubY = 0f
    }

    /** Geser satu jari saat diperbesar; melewati tepi = jeli (atau melanjutkan gulir daftar untuk sumbu tegak). */
    fun drag(pan: Offset) {
        if (!on) return
        rawX += pan.x; rawY += pan.y
        tx = ZoomMath.clampOffset(rawX, w, scale)
        val cy = ZoomMath.clampOffset(rawY, h, scale)
        ty = cy
        val rest = rawY - cy
        rawY = if (rest != 0f) cy + (sink?.invoke(rest) ?: rest) else cy
        rubX = ZoomMath.rubber(rawX - tx, cap); rubY = ZoomMath.rubber(rawY - ty, cap)
    }

    fun release(vx: Float, vy: Float, fast: Boolean) {
        dragging = false
        val pulledX = rubX != 0f; val pulledY = rubY != 0f
        rawX = tx; rawY = ty
        if (fast && on) { fvx = if (pulledX) 0f else vx; fvy = if (pulledY) 0f else vy }
        vRx = 0f; vRy = 0f
        kick++
    }

    /** Satu langkah per frame untuk: pantulan spring (skala & jeli) dan inersia geser; berhenti sendiri saat diam. */
    suspend fun run() {
        var last = 0L
        val k = 260f; val c = 2f * 0.78f * Math.sqrt(k.toDouble()).toFloat()      // spring lembut, sedikit kenyal
        while (true) {
            val t = androidx.compose.runtime.withFrameNanos { it }
            val dt = if (last == 0L) 16f else ((t - last) / 1_000_000f).coerceIn(1f, 40f); last = t
            val ds = dt / 1000f
            if (!dragging) {
                // jeli kembali ke tepi
                vRx += (-k * rubX - c * vRx) * ds; rubX += vRx * ds
                vRy += (-k * rubY - c * vRy) * ds; rubY += vRy * ds
                // skala kembali ke 1×..batas
                val target = ZoomMath.settleScale(scale, ZoomMath.MIN_SCALE, zmax)
                if (target != scale || vS != 0f) {
                    vS += (-k * (scale - target) - c * vS) * ds; scale += vS * ds
                    if (Math.abs(scale - target) < 0.002f && Math.abs(vS) < 0.02f) { scale = target; vS = 0f }
                    tx = ZoomMath.clampOffset(tx, w, scale); ty = ZoomMath.clampOffset(ty, h, scale)
                    rawX = tx; rawY = ty
                    if (scale <= 1.001f) { scale = 1f; tx = 0f; ty = 0f }
                }
            }
            if (fvx != 0f || fvy != 0f) {
                val nx = tx + fvx * dt; tx = ZoomMath.clampOffset(nx, w, scale); if (tx != nx) fvx = 0f
                val ny = ty + fvy * dt; val cy = ZoomMath.clampOffset(ny, h, scale); ty = cy
                if (cy != ny) { val un = sink?.invoke(ny - cy) ?: (ny - cy); if (un != 0f || sink == null) fvy = 0f }
                val f = Math.pow(0.994, dt.toDouble()).toFloat(); fvx *= f; fvy *= f
                if (Math.hypot(fvx.toDouble(), fvy.toDouble()) < 0.02) { fvx = 0f; fvy = 0f }
                rawX = tx; rawY = ty
            }
            val restS = Math.abs(scale - ZoomMath.settleScale(scale, ZoomMath.MIN_SCALE, zmax)) < 0.002f && vS == 0f
            if (!dragging && fvx == 0f && fvy == 0f && restS && Math.abs(rubX) < 0.3f && Math.abs(rubY) < 0.3f && Math.abs(vRx) < 1f && Math.abs(vRy) < 1f) { rubX = 0f; rubY = 0f; vRx = 0f; vRy = 0f; return }
        }
    }

    suspend fun animateTo(target: Float, at: Offset) {
        grab(); rubX = 0f; rubY = 0f
        val s0 = scale; val x0 = tx; val y0 = ty
        val k = target / s0
        val x1 = if (target <= 1f) 0f else ZoomMath.clampOffset(ZoomMath.focalOffset(x0, at.x, w, k), w, target)
        val y1 = if (target <= 1f) 0f else ZoomMath.clampOffset(ZoomMath.focalOffset(y0, at.y, h, k), h, target)
        androidx.compose.animation.core.animate(0f, 1f, animationSpec = androidx.compose.animation.core.spring(0.82f, 320f)) { v, _ ->
            scale = s0 + (target - s0) * v; tx = x0 + (x1 - x0) * v; ty = y0 + (y1 - y0) * v
        }
        if (target <= 1f) { scale = 1f; tx = 0f; ty = 0f }
        rawScale = scale; rawX = tx; rawY = ty
    }
    suspend fun reset() { animateTo(1f, Offset.Zero) }
    /** Ketuk dua kali: zoom ke ~2,5× tepat di titik ketukan, atau kembali ke 1× dengan offset 0. */
    suspend fun toggle(at: Offset) { animateTo(ZoomMath.doubleTapTarget(scale, ztap), at) }
}

/** Cubit dua jari = zoom di titik jari; saat sudah zoom, satu jari menggeser (dengan luncuran & efek jeli di tepi). */
private fun Modifier.zoomable(z: Zoom): Modifier = this
    .onSizeChanged { z.w = it.width.toFloat(); z.h = it.height.toFloat() }
    .pointerInput(z) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            z.grab()
            var pan0 = Offset.Zero
            var active = false
            var vx = 0f; var vy = 0f
            var lastT = android.os.SystemClock.uptimeMillis()
            do {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val n = ev.changes.count { it.pressed }
                if (n >= 2) active = true
                else if (z.on && !active) { pan0 += ev.calculatePan(); if (pan0.getDistance() > viewConfiguration.touchSlop) { active = true; z.dragging = true } }
                if (active && n > 0) {
                    val pan = ev.calculatePan()
                    if (n >= 2) { z.pinch(ev.calculateZoom(), ev.calculateCentroid(), pan); vx = 0f; vy = 0f }
                    else {
                        val now = android.os.SystemClock.uptimeMillis(); val dt = (now - lastT).coerceAtLeast(1L).toFloat(); lastT = now
                        z.dragging = true; z.drag(pan)
                        vx = pan.x / dt * 0.7f + vx * 0.3f; vy = pan.y / dt * 0.7f + vy * 0.3f
                    }
                    ev.changes.forEach { if (it.positionChanged()) it.consume() }
                }
            } while (ev.changes.any { it.pressed })
            val fast = android.os.SystemClock.uptimeMillis() - lastT <= 90 && Math.hypot(vx.toDouble(), vy.toDouble()) >= 0.05
            z.release(vx, vy, fast)
        }
    }

/**
 * Pendeteksi ketuk cepat: ketuk sekali dipicu setelah jendela [gap] ms (bukan 300 ms bawaan) bila tak ada ketukan kedua; ketuk dua kali dan tekan lama tetap didukung.
 * Tekan lama hanya terpicu bila satu jari diam di dalam batas gerak (tidak menggeser/menggulir dan tidak mencubit 2 jari).
 * Gestur yang dimakan pihak lain (gulir, cubit) dibatalkan tanpa memicu apa pun.
 */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectQuickTaps(
    gap: Long = 170L, onLongPress: (Offset) -> Unit = {}, onDoubleTap: (Offset) -> Unit = {}, onTap: (Offset) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = true)
        val slop = viewConfiguration.touchSlop
        val up = try {
            withTimeout(viewConfiguration.longPressTimeoutMillis) {
                var res: androidx.compose.ui.input.pointer.PointerInputChange? = null
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Main)
                    if (ev.changes.all { !it.isConsumed && it.previousPressed && !it.pressed }) { res = ev.changes[0]; break }
                    if (ev.changes.count { it.pressed } > 1) break
                    if (ev.changes.any { it.isConsumed || it.position.x < 0f || it.position.y < 0f || it.position.x > size.width || it.position.y > size.height }) break
                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if ((c.position - down.position).getDistance() > slop) break
                    val fin = awaitPointerEvent(PointerEventPass.Final)
                    if (fin.changes.any { it.isConsumed }) break
                }
                res
            }
        } catch (e: androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException) {
            onLongPress(down.position); waitForUpOrCancellation(); return@awaitEachGesture
        } ?: return@awaitEachGesture
        up.consume()
        val second = withTimeoutOrNull(gap) { awaitFirstDown(requireUnconsumed = true) }
        if (second == null) { onTap(up.position); return@awaitEachGesture }
        val up2 = waitForUpOrCancellation()
        if (up2 != null) { up2.consume(); onDoubleTap(second.position) }
    }
}

private fun Modifier.zoomLayer(z: Zoom): Modifier = this.graphicsLayer {
    transformOrigin = TransformOrigin(0.5f, 0.5f)
    scaleX = z.scale; scaleY = z.scale
    translationX = z.tx + z.rubX; translationY = z.ty + z.rubY
}

/**
 * Bilah gulir cepat di tepi kanan (mode scroll): muncul saat menggulir/disentuh, menghilang halus ~1,2 dtk setelah diam.
 * Tekan/ketuk jalur atau seret = loncat ke posisi chapter itu secara langsung; saat diseret jempol menebal & merah, plus pil "hal. X / N".
 */
@Composable
private fun BoxScope.FastScrollBar(list: androidx.compose.foundation.lazy.LazyListState, first: Int, total: Int, page: Int) {
    val firstNow by androidx.compose.runtime.rememberUpdatedState(first)
    val totalNow by androidx.compose.runtime.rememberUpdatedState(total)
    val sc = rememberCoroutineScope()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val d = androidx.compose.ui.platform.LocalDensity.current
    var dragging by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }
    var trackPx by remember { mutableStateOf(0f) }
    val thumbPx = with(d) { 56.dp.toPx() }
    val scrolling = list.isScrollInProgress
    LaunchedEffect(scrolling, dragging) {
        if (scrolling || dragging) visible = true else { kotlinx.coroutines.delay(1200); visible = false }
    }
    val progress by remember(list, first, total) {
        derivedStateOf {
            val li = list.layoutInfo; val f = li.visibleItemsInfo.firstOrNull()
            if (f == null) 0f else ZoomMath.scrubProgress((f.index - first).coerceIn(0, total), (-f.offset / f.size.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f), total + 1)
        }
    }
    val width by androidx.compose.animation.core.animateDpAsState(if (dragging) 8.dp else 4.dp, tween(150), label = "fsW")
    val color by androidx.compose.animation.animateColorAsState(if (dragging) Color(0xFFE0242B) else Color(0xD9FFFFFF), tween(150), label = "fsC")
    val borderColor by androidx.compose.animation.animateColorAsState(if (dragging) Color(0x33FFFFFF) else Color(0xFF7D8594).copy(alpha = 0.48f), tween(150), label = "fsB")
    val alpha by androidx.compose.animation.core.animateFloatAsState(if (visible || dragging) 1f else 0f, tween(if (visible || dragging) 150 else 320), label = "fsA")
    val slideX by androidx.compose.animation.core.animateDpAsState(if (visible || dragging) 0.dp else 8.dp, tween(260), label = "fsX")
    val glow by androidx.compose.animation.core.animateDpAsState(if (dragging) 8.dp else 1.5.dp, tween(150), label = "fsG")
    val glowColor by androidx.compose.animation.animateColorAsState(if (dragging) Color(0xFFE0242B) else Color(0x40000000), tween(150), label = "fsGC")
    fun seek(y: Float) {
        val (n, f) = ZoomMath.scrubTarget(ZoomMath.scrubRatio(y, trackPx, thumbPx), totalNow + 1)      // sampai kartu pembatas chapter ini, tidak lebih
        val i = firstNow + n
        val size = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == i }?.size ?: 0
        sc.launch { list.scrollToItem(i, (f * size).toInt()) }
    }
    Box(
        Modifier.align(Alignment.CenterEnd).fillMaxHeight()
            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility).windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
            .padding(top = 72.dp, bottom = 80.dp, end = 4.dp)
            .onSizeChanged { trackPx = it.height.toFloat() },
    ) {
        if (alpha > 0.01f) {
            Row(
                Modifier.align(Alignment.TopEnd)
                    .offset { androidx.compose.ui.unit.IntOffset(slideX.roundToPx(), (progress * (trackPx - thumbPx)).coerceAtLeast(0f).toInt()) }
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnimatedVisibility(
                    dragging,
                    enter = fadeIn(tween(120)) + androidx.compose.animation.scaleIn(tween(140), initialScale = 0.85f, transformOrigin = TransformOrigin(1f, 0.5f)),
                    exit = fadeOut(tween(100)) + androidx.compose.animation.scaleOut(tween(100), targetScale = 0.9f, transformOrigin = TransformOrigin(1f, 0.5f)),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Hal $page / $total", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                            modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xF22C2F36)).border(1.dp, Color(0x1AFFFFFF), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                        androidx.compose.foundation.layout.Spacer(Modifier.width(10.dp))
                    }
                }
                Box(
                    Modifier.graphicsLayer { this.alpha = alpha }
                        .shadow(glow, CircleShape, clip = false, ambientColor = glowColor, spotColor = glowColor)
                        .width(width).height(56.dp).background(color, CircleShape).border(0.5.dp, borderColor, CircleShape),
                )
            }
        }
        Box(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(32.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume(); dragging = true
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        seek(down.position.y)
                        do {
                            val ev = awaitPointerEvent()
                            ev.changes.forEach { if (it.positionChanged()) seek(it.position.y); it.consume() }
                        } while (ev.changes.any { it.pressed })
                        dragging = false
                    }
                },
        )
    }
}

/** Gradien tetap di tepi layar (tidak ikut bergeser bersama bilah, jadi tidak ada celah kosong saat efek pegas memantul). */
@Composable
private fun BoxScope.Scrim(visible: Boolean, top: Boolean, height: androidx.compose.ui.unit.Dp) {
    AnimatedVisibility(visible, Modifier.align(if (top) Alignment.TopCenter else Alignment.BottomCenter), enter = fadeIn(tween(130)), exit = fadeOut(tween(300, delayMillis = 100, easing = androidx.compose.animation.core.FastOutSlowInEasing))) {
        Box(Modifier.fillMaxWidth().height(height).background(if (top) ScrimTop else ScrimBottom))
    }
}

/** Animasi memuat tanpa teks: tiga titik yang berdenyut bergantian. */
@Composable
internal fun LoadingDots(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "dots")
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0..2) {
            val a by t.animateFloat(0.25f, 1f, infiniteRepeatable(tween(520, delayMillis = i * 150), RepeatMode.Reverse), label = "d$i")
            Box(Modifier.size(9.dp).graphicsLayer { scaleX = 0.6f + 0.4f * a; scaleY = 0.6f + 0.4f * a; alpha = a }.clip(CircleShape).background(Nn.Red))
        }
    }
}

/** Kerangka halaman saat gambar dimuat: kilau bergerak halus + teks singkat `"Memuat halaman <N>..."`. */
@Composable
private fun PageSkeleton(modifier: Modifier, pageNum: Int = 0) {
    val t = rememberInfiniteTransition(label = "sk")
    val x by t.animateFloat(-1f, 2f, infiniteRepeatable(tween(1300), RepeatMode.Restart), label = "x")
    Box(modifier.background(Color(0xFF0B1018)).drawBehind {
        val w = size.width
        drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color.Transparent, Color(0x1AFFFFFF), Color.Transparent), startX = x * w - w * 0.4f, endX = x * w + w * 0.4f))
    }, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LoadingDots()
            if (pageNum > 0) {
                Text("Memuat halaman $pageNum...", color = Nn.Mu, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

private val UUID_OR_HASH_RE = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$|^[0-9a-fA-F]{12,}$")

/** `true` bila string adalah UUID, hash acak, URL, atau penanda internal — DILARANG tampil sebagai label chapter di UI. */
private fun isRandomChapterSlug(s: String): Boolean {
    val t = s.trim()
    if (t.isEmpty() || t == KomikResume.AUTO) return true
    if (t.startsWith("http://", true) || t.startsWith("https://", true)) return true
    if (UUID_OR_HASH_RE.matches(t)) return true
    return t.length >= 16 && ' ' !in t && t.count { it.isDigit() } >= 4 && t.count { it.isLetter() } >= 4
}

/** Bersihkan pesan error chapter agar URL mentah, slug acak, atau nama kelas exception tidak pernah bocor ke layar pengguna. */
internal fun cleanReaderError(raw: String?): String {
    val s = raw?.trim().orEmpty()
    if (s.isEmpty() || "http://" in s.lowercase() || "https://" in s.lowercase() || "exception" in s.lowercase() || "socket" in s.lowercase() || "timeout" in s.lowercase() || "unable to resolve" in s.lowercase() || s.length > 140) {
        return "Gagal memuat chapter. Cek internetmu, lalu coba lagi."
    }
    return s
}

/** Kunci cache Coil bersih: hapus query cache-buster sementara (`t`, `ts`, `_`, `rand`) agar cache disk & memori tetap hit optimal. */
private fun cleanImageCacheKey(url: String): String {
    val qIdx = url.indexOf('?')
    if (qIdx < 0) return url
    val base = url.substring(0, qIdx)
    val kept = url.substring(qIdx + 1).split('&').filter { part ->
        val k = part.substringBefore('=').lowercase()
        k.isNotEmpty() && k !in setOf("t", "ts", "_", "rand", "cb", "nocache", "v")
    }
    return if (kept.isEmpty()) base else "$base?${kept.joinToString("&")}"
}

private val SpringIn = androidx.compose.animation.core.spring<androidx.compose.ui.unit.IntOffset>(0.78f, androidx.compose.animation.core.Spring.StiffnessMediumLow)
private val SpringOut = androidx.compose.animation.core.spring<androidx.compose.ui.unit.IntOffset>(1f, androidx.compose.animation.core.Spring.StiffnessMedium)
private val ScrimTop = androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xE605080D), Color(0x9905080D), Color.Transparent))
private val ScrimBottom = androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color(0x9905080D), Color(0xE605080D)))

/**
 * Pembaca chapter (Mode Baca): gulir atau slide, layar penuh imersif, bilah dengan gradien & animasi pegas yang menghilang sendiri
 * saat digulir, seek halaman, chapter sebelumnya/berikutnya, posisi halaman diingat, riwayat & EXP baca ke akun (sama dengan Ninokuu web).
 */
@Composable
fun KomikReaderScreen(src: String, id: String, startCh: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val sc = rememberCoroutineScope()
    val prefs = com.ninonime.app.data.Supa.prefs()
    val isLocal = src == com.ninonime.app.data.komik.KomikDownloads.LOCAL_SRC
    val isMature = src == com.ninonime.app.data.komik.DoujindesuSource.SOURCE_ID
    if (isMature) {
        SecureScreenEffect(enabled = true)
        LaunchedEffect(com.ninonime.app.data.MatureMode.show, com.ninonime.app.data.MatureMode.confirmed) {
            if (!com.ninonime.app.data.MatureMode.show || !com.ninonime.app.data.MatureMode.confirmed) onBack()
        }
    }
    val resumeHint = remember(src, id) { KomikResume.consume(src, id) }
    // [startId] = awal gulungan, chapter yang dipilih pengguna. Chapter yang sedang terlihat adalah chId di bawah; layar yang dibuat ulang mulai dari sana
    var savedCh by rememberSaveable { mutableStateOf(startCh) }
    var startId by remember { mutableStateOf(savedCh) }
    var d by remember {
        mutableStateOf(
            when {
                isLocal -> null
                isMature -> com.ninonime.app.data.komik.DoujindesuSource.cachedDetail(id)?.let { com.ninonime.app.data.komik.DoujindesuSource.toKomikDetail(it) }
                else -> KomikCache.detail(src, id)
            },
        )
    }
    var detailErr by remember(src, id) { mutableStateOf<String?>(null) }
    var detailTick by remember(src, id) { mutableIntStateOf(0) }
    LaunchedEffect(src, id, startId, detailTick) {
        detailErr = null
        if (isLocal) {
            val localD = runCatching { com.ninonime.app.data.komik.KomikDownloads.localDetail(ctx, id, startId) }.getOrNull()
            if (localD != null) {
                d = localD
                if (startId == KomikResume.AUTO) {
                    val resolved = localD.chapters.firstOrNull()?.id
                    if (!resolved.isNullOrBlank()) startId = resolved
                    else detailErr = "Belum ada chapter tersimpan untuk dibaca."
                }
            } else if (startId == KomikResume.AUTO) {
                detailErr = "File komiknya tidak ditemukan di HP."
            }
            return@LaunchedEffect
        }
        if (isMature) {
            val curD = d ?: runCatching { com.ninonime.app.data.komik.DoujindesuSource.toKomikDetail(com.ninonime.app.data.komik.DoujindesuSource.detail(id)) }
                .onFailure { if (startId == KomikResume.AUTO) detailErr = it.message ?: "Gagal memuat detail komik 18+." }
                .getOrNull()
            if (curD != null) {
                d = curD
                if (startId == KomikResume.AUTO) {
                    val resolved = curD.chapters.lastOrNull()?.id
                    if (resolved != null) startId = resolved else detailErr = "Belum ada chapter untuk dibaca."
                }
            }
            return@LaunchedEffect
        }
        val stored = d
        val curD = stored ?: runCatching { KomikApi.detail(src, id).also { KomikCache.putDetail(src, id, it) } }
            .onFailure { if (startId == KomikResume.AUTO) detailErr = it.message ?: "Gagal memuat detail komik." }
            .getOrNull()
        if (curD != null) {
            d = curD
            if (startId == KomikResume.AUTO) {
                val link = resumeHint?.link
                var resolved = if (link == null) KomikResume.resolveFromDetail(src, id, curD, resumeHint?.chapterLabel.orEmpty(), resumeHint?.page ?: 1) else ComicLink.find(curD.chapters, link)?.id
                // tautan ke chapter yang baru terbit: daftar di ingatan HP bisa belum memuatnya, jadi diambil ulang sekali
                if (resolved == null && link != null && stored != null) {
                    val newer = try { KomikApi.detail(src, id, fresh = true) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
                    if (newer != null) { KomikCache.putDetail(src, id, newer); d = newer; resolved = ComicLink.find(newer.chapters, link)?.id }
                }
                if (resolved != null) startId = resolved
                else if (link != null) detailErr = "Chapter ${link.label} tidak ada di daftar komik ini. Mungkin sudah dihapus dari sumbernya.".replace("  ", " ")
                else detailErr = "Belum ada chapter untuk dibaca."
            }
        }
    }
    val chapters = d?.chapters.orEmpty()
    val mode = KomikSettings.readMode.value   // satu sumber dengan halaman Pengaturan (tersimpan di HP)
    // slide tidak tersedia untuk manhwa/manhua (strip panjang)
    val kindText = (d?.type.orEmpty() + " " + d?.tags.orEmpty().joinToString(" ")).lowercase()
    var stripSeen by remember(id) { mutableStateOf(false) }
    val longStrip = "manhwa" in kindText || "manhua" in kindText || stripSeen
    val slide = mode == "slide" && !longStrip
    // gulungan chapter (ReaderStrip): mode Scroll menyambung ke chapter berikutnya. Slide dan 18+ tetap satu chapter
    val chained = !slide && !isMature
    var run by remember { mutableIntStateOf(0) }          // naik = gulungan dimuat ulang
    var startAt by remember { mutableIntStateOf(0) }      // halaman awal yang diminta; 0 = posisi yang tersimpan
    var forceId by remember { mutableStateOf("") }        // chapter ini diambil ulang dari situsnya, bukan dari ingatan
    var hintUsed by remember { mutableStateOf(false) }    // petunjuk "Lanjut baca" hanya untuk chapter pertama
    val runKey = "$startId|$run"
    val chain = remember(runKey) { ReaderChain() }
    val list = remember(runKey) { LazyListState() }
    val spot by remember(runKey) { derivedStateOf { ReaderStrip.at(chain.parts, list.firstVisibleItemIndex) } }
    val part = if (chained) spot.part else 0
    // chapter yang sedang dibaca: berganti begitu halaman pertamanya sampai di atas layar, dan kembali saat digulir naik
    val chId = chain.parts.getOrNull(part)?.id ?: startId
    LaunchedEffect(chId) { savedCh = chId }
    val guard = remember(src, id) { ReaderGuard() }
    LaunchedEffect(runKey) { guard.restart() }
    val idx = chapters.indexOfFirst { it.id == chId }
    val cur = chapters.getOrNull(idx)
    val prev = if (idx >= 0) chapters.getOrNull(idx + 1) else null        // lebih lama
    val next = if (idx > 0) chapters.getOrNull(idx - 1) else null         // lebih baru
    val displayTitle = d?.title?.ifBlank { null } ?: resumeHint?.title.orEmpty()
    val likeChKey = cur?.ch?.takeIf { it.isNotBlank() } ?: resumeHint?.chapterLabel?.takeIf { it.isNotBlank() } ?: chId.takeIf { it != KomikResume.AUTO }.orEmpty()
    var chLiked by remember(src, id, likeChKey) { mutableStateOf(false) }
    var chLikeCount by remember(src, id, likeChKey) { mutableStateOf(0) }
    var chLikeBusy by remember(src, id, likeChKey) { mutableStateOf(false) }
    LaunchedEffect(src, id, likeChKey, com.ninonime.app.data.Supa.session?.userId) {
        if (isLocal || isMature || likeChKey.isEmpty()) return@LaunchedEffect
        if (part > 0) delay(350)                          // digulir cepat melewati beberapa chapter: yang hanya lewat tidak ditanyakan
        val info = runCatching { KomikApi.likeInfo(src, id, likeChKey) }.getOrNull()
        if (info != null) { chLiked = info.liked; chLikeCount = info.count }
    }
    fun toggleChLike() {
        if (com.ninonime.app.data.Supa.session == null) { NnToast.show("Masuk dulu untuk memberi like."); return }
        if (chLikeBusy) return
        val oldLiked = chLiked
        val oldCount = chLikeCount
        val nextOn = !oldLiked
        chLikeBusy = true
        chLiked = nextOn
        chLikeCount = (oldCount + if (nextOn) 1 else -1).coerceAtLeast(0)
        sc.launch {
            try {
                KomikApi.setLike(src, id, likeChKey, d?.title.orEmpty(), nextOn)
                if (nextOn) {
                    NnToast.show("Kamu menyukai chapter ini")
                    launch {
                        runCatching { com.ninonime.app.data.Account.refreshProfile() }
                        runCatching { com.ninonime.app.data.Exp.refresh() }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                chLiked = oldLiked
                chLikeCount = oldCount
                NnToast.show(e.message ?: "Gagal menyimpan like. Coba lagi.")
            } finally {
                chLikeBusy = false
            }
        }
    }

    val set: KomikPageSet? = chain.parts.getOrNull(part)?.set
    val firstSet: KomikPageSet? = chain.parts.firstOrNull()?.set
    var err by remember(runKey) { mutableStateOf<String?>(null) }
    /** [opened] false = hanya disiapkan di bawah: belum dihitung dibuka. */
    suspend fun loadPages(cid: String, opened: Boolean, force: Boolean): KomikPageSet = when {
        isLocal -> com.ninonime.app.data.komik.KomikDownloads.localPages(ctx, cid, opened)
        isMature -> com.ninonime.app.data.komik.DoujindesuSource.chapterPages(ctx, id, cid)
        else -> KomikReader.pages(src, cid, force)
    }
    LaunchedEffect(runKey) {
        if (startId == KomikResume.AUTO) return@LaunchedEffect
        err = null
        try {
            chain.start(StripPart(startId, loadPages(startId, opened = true, force = forceId == startId)))
            forceId = ""
        }
        catch (e: KomikError) { err = e.message } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { err = e.message?.takeIf { it.isNotBlank() } ?: "Gagal memuat chapter." }
    }

    val zoom = remember(runKey) { Zoom() }
    zoom.sink = { rest -> rest + list.dispatchRawDelta(-rest / zoom.scale) * zoom.scale }
    LaunchedEffect(zoom.kick) { if (zoom.kick > 0) zoom.run() }
    var ui by remember { mutableStateOf(true) }
    LaunchedEffect(zoom.on) { if (zoom.on) ui = false }   // saat zoom layar polos: semua bilah tersembunyi
    val total = set?.images?.size ?: 0
    // pengaturan baca (tersimpan di HP)
    var rtl by remember { mutableStateOf(prefs.getString("nk_read_dir", "ltr") == "rtl") }
    // semua pilihan baca satu sumber dengan halaman Pengaturan (KomikSettings)
    val K = KomikSettings
    val autoHide = K.autoHide.value
    val full = K.screen.value == "full"
    val autoScroll = K.autoScroll.value.toIntOrNull() ?: 0
    val autoNext = K.autoNext.value.toIntOrNull() ?: 0
    val lpShare = K.longShare.value
    val saver = K.saver.value
    var menu by remember { mutableStateOf(false) }
    var chSheet by remember { mutableStateOf(false) }
    var talk by remember { mutableStateOf<ChapterRoom?>(null) }       // halaman komentar yang sedang terbuka
    zoom.zmax = ZoomMath.MAX_SCALE; zoom.ztap = ZoomMath.DOUBLE_TAP_SCALE
    zoom.cap = 40f * androidx.compose.ui.platform.LocalDensity.current.density
    val onRatio = { rt: Float -> if (rt > 2.3f && !stripSeen) { stripSeen = true; if (mode == "slide") NnToast.show("Halamannya panjang, jadi dipindah ke mode Scroll.") } }
    // tablet miring: Scroll di kolom tengah, Slide dua halaman berdampingan
    val wide = com.ninonime.app.ui.screens.isWideWindow()
    val side = readerSide()
    // halaman terakhir yang dilihat, dipakai bersama mode scroll & slide agar posisinya selalu sama saat berganti mode
    var curPage by remember(runKey) {
        val hinted = resumeHint?.page?.takeIf { it > 1 && !hintUsed }
        mutableIntStateOf(
            when {
                startAt > 0 -> startAt
                isMature -> hinted ?: com.ninonime.app.data.komik.DoujinLibrary.lastPageFor(id, startId).takeIf { it > 1 } ?: 1
                else -> KomikReader.readPos(src, id, startId).takeIf { it > 1 } ?: hinted ?: 1
            },
        )
    }
    var slidePage by remember(runKey) { mutableIntStateOf(curPage) }
    // slide: nilai awal slidePage belum tentu halaman sebenarnya; jangan simpan sebelum pager melaporkan halaman pertamanya (dulu menimpa posisi dengan halaman 1)
    var slideReported by remember(runKey, slide) { mutableStateOf(false) }
    var resumed by remember(runKey) { mutableStateOf(false) }
    val page = if (slide) slidePage else spot.page
    // chapter berikutnya disiapkan saat sisa halamannya tinggal sedikit; satu efek ini saja yang memintanya, jadi tidak pernah dobel
    val nextUp = remember(chapters, chain.parts, chained) { if (chained) ReaderStrip.nextOf(chapters, chain.parts) else null }
    LaunchedEffect(runKey, nextUp?.id, chain.tries) {
        val n = nextUp ?: return@LaunchedEffect
        chain.follow(n, at = { if (resumed) spot else StripSpot(0, 1) }) { loadPages(it, opened = false, force = false) }
    }

    // Sliding-window prefetch (5 panel awal + 5 panel di depan panel aktif, menyambung ke chapter berikutnya; dibatalkan bersih saat gulungan diganti)
    val prefetchDisposables = remember(runKey, saver) { ArrayList<coil.request.Disposable>() }
    androidx.compose.runtime.DisposableEffect(runKey, saver) {
        onDispose {
            prefetchDisposables.forEach { runCatching { it.dispose() } }
            prefetchDisposables.clear()
        }
    }
    LaunchedEffect(runKey, firstSet, saver, slide) {
        val imgs = firstSet?.images ?: return@LaunchedEffect
        if (imgs.isEmpty()) return@LaunchedEffect
        val loader = coil.Coil.imageLoader(ctx)
        val enqueued = HashSet<String>(imgs.size)
        fun prefetch(pages: List<Pair<String, String>>) {
            for ((u, ref) in pages) if (enqueued.add(u)) prefetchDisposables.add(loader.enqueue(buildPageImageRequest(ctx, u, ref, src, saver, crossfadeMs = 0)))
            if (prefetchDisposables.size > 80) prefetchDisposables.removeAll { it.isDisposed }
        }
        // 1. Prefetch awal: 5 panel pertama + sekitar posisi resume bila membuka dari tengah
        prefetch(ReaderStrip.ahead(chain.parts, StripSpot(0, 0), 5))
        val resumeIdx = (curPage - 1).coerceIn(0, imgs.lastIndex)
        if (resumeIdx > 0) prefetch(ReaderStrip.ahead(chain.parts, StripSpot(0, resumeIdx), 6))
        // 2. Sliding-window: pantau panel aktif (mode Gulir & Slide) lalu prefetch 5 panel di depan
        snapshotFlow { ReaderStrip.ahead(chain.parts, if (slide) StripSpot(0, slidePage) else spot, 5) }.distinctUntilChanged().collect { prefetch(it) }
    }
    var wasSlide by remember { mutableStateOf(slide) }
    LaunchedEffect(slide) { if (wasSlide && !slide && set != null) list.scrollToItem((curPage - 1).coerceAtLeast(0)); wasSlide = slide }
    val cleanHintCh = resumeHint?.chapterLabel.orEmpty().takeIf {
        !isRandomChapterSlug(it) && !it.startsWith("/") && !it.startsWith("content://", ignoreCase = true) && !it.startsWith("file://", ignoreCase = true)
    }.orEmpty()
    fun labelOf(cid: String): String = chapters.firstOrNull { it.id == cid }?.ch.orEmpty().takeUnless(::isRandomChapterSlug)
        ?: cleanHintCh.takeIf { cid == startId && !hintUsed && it.isNotEmpty() }
        ?: com.ninonime.app.data.komik.KomikStorageLogic.cleanDisplayChapter(cid).takeUnless(::isRandomChapterSlug).orEmpty()
    val label = remember(chapters, chId, startId, hintUsed) { labelOf(chId) }
    /** Ruang reaksi dan komentar chapter [cid]; null = tidak ada (berkas di HP, 18+, atau daftar chapternya belum dimuat). */
    fun roomOf(cid: String): ChapterRoom? = if (isLocal || isMature) null else chapters.firstOrNull { it.id == cid }?.ch?.takeIf { it.isNotBlank() }?.let { ChapterSocial.room(src, id, it) }
    val room = remember(chapters, chId, com.ninonime.app.data.Supa.session?.userId) { roomOf(chId) }
    LaunchedEffect(room) { delay(400); room?.load() }
    val autoHideNow by androidx.compose.runtime.rememberUpdatedState(autoHide)
    val uiNow by androidx.compose.runtime.rememberUpdatedState(ui)
    var uiShownAt by remember { mutableStateOf(0L) }
    LaunchedEffect(ui) { if (ui) uiShownAt = System.currentTimeMillis() }

    // layar penuh imersif (disembunyikan setelah transisi masuk selesai supaya halaman di belakang tidak melonjak)
    val act = ctx as? Activity
    LaunchedEffect(act, full, ui, menu, chSheet, talk != null) {
        if (act == null) return@LaunchedEffect
        val ctl = WindowCompat.getInsetsController(act.window, act.window.decorView)
        ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        // bilah status & navigasi HP disembunyikan lebih dulu saat kontrol ditutup agar tidak tertinggal di atas halaman
        // navigasi usapan: bilah bawah dibiarkan supaya sekali usap langsung pulang ke Home
        if (full && !ui && !menu && !chSheet && talk == null) ctl.hide(com.ninonime.app.ui.common.SystemNav.hideable(act)) else ctl.show(WindowInsetsCompat.Type.systemBars())
    }
    DisposableEffect(act, isLocal) {
        onDispose {
            act?.let { WindowCompat.getInsetsController(it.window, it.window.decorView).show(WindowInsetsCompat.Type.systemBars()) }
            if (isLocal) guard.chapters.forEach { com.ninonime.app.data.komik.KomikDownloads.onReaderExit(it) } else KomikReader.flush()
        }
    }
    // keluar: bilah status dimunculkan lebih dulu selagi pembaca masih menutupi layar, baru kembali — halaman info tidak "tertekan" turun
    var leaving by remember { mutableStateOf(false) }
    fun exit() {
        if (leaving) return
        leaving = true
        if (full && act != null) {
            WindowCompat.getInsetsController(act.window, act.window.decorView).show(WindowInsetsCompat.Type.systemBars())
            sc.launch { delay(170); onBack() }
        } else onBack()
    }

    // buka chapter: tandai terbaca, ingat sebagai terakhir dibuka, lanjut dari halaman terakhir
    LaunchedEffect(runKey, if (isMature) label else "", d?.title) {
        if (startId != KomikResume.AUTO) {
            if (isMature) {
                com.ninonime.app.data.komik.DoujinLibrary.recordHistory(
                    slug = id,
                    title = displayTitle.ifBlank { id },
                    coverUrl = d?.cover.orEmpty(),
                    lastChapterSlug = chId,
                    lastChapterNum = label,
                    lastChapterTitle = cur?.title.orEmpty(),
                    lastPage = curPage,
                    totalPages = set?.images?.size ?: 0,
                )
            } else {
                KomikReadMarks.mark(src, id, startId)
                KomikReader.setLastChapterId(src, id, startId)
            }
        }
        ui = true
    }
    LaunchedEffect(runKey, firstSet) {
        val s = firstSet ?: return@LaunchedEffect
        val at = if (isMature || startAt > 0) curPage else KomikReader.readPos(src, id, startId)
        if (!slide && at > 1 && (at < s.images.size || startAt == s.images.size)) list.scrollToItem(at - 1)
        resumed = true
        // bilah tersembunyi sendiri setelah sebentar agar halaman langsung terlihat penuh
        if (!slide && autoHide) { delay(1800); ui = false }
    }
    // posisi halaman → HP seketika, ke akun (riwayat) berkala (18+ terisolasi khusus di DoujinLibrary)
    LaunchedEffect(set, d?.title, slide, chained) {
        val s = set ?: return@LaunchedEffect
        if (chained) return@LaunchedEffect                // mode Scroll: dicatat efek berikutnya
        val x = d
        guard.enter(chId, android.os.SystemClock.elapsedRealtime())
        snapshotFlow { if (slide) slidePage else spot.page }.collect { p ->
            if (!resumed && !slide) return@collect
            if (slide && !slideReported) return@collect
            curPage = p
            if (isMature) {
                com.ninonime.app.data.komik.DoujinLibrary.recordHistory(
                    slug = id,
                    title = displayTitle.ifBlank { id },
                    coverUrl = x?.cover.orEmpty(),
                    lastChapterSlug = chId,
                    lastChapterNum = label,
                    lastChapterTitle = cur?.title.orEmpty(),
                    lastPage = p,
                    totalPages = s.images.size,
                )
            } else {
                KomikReader.savePos(src, id, chId, p, s.images.size)
                if (isLocal) {
                    if (s.images.isNotEmpty() && p >= s.images.size) com.ninonime.app.data.komik.KomikDownloads.noteFinished(chId)
                } else {
                    KomikReader.saveTotal(src, id, label, s.images.size)
                    if (x != null) KomikReader.noteRead(src, id, x.title, x.cover, label, p)
                }
            }
        }
    }
    // mode Scroll: catatan mengikuti chapter yang terlihat. Menggulir naik ke chapter yang sudah lewat tidak mengubah riwayat, dan tiap chapter
    // hanya sekali ditandai terbaca (ReaderGuard). Chapter yang baru disiapkan di bawah belum dicatat apa pun
    val noted = remember(runKey) { arrayOf("") }
    LaunchedEffect(runKey, chained, d?.title) {
        if (!chained) return@LaunchedEffect
        val x = d
        snapshotFlow { if (resumed) spot else null }.collect { s ->
            val c = chain.parts.getOrNull((s ?: return@collect).part) ?: return@collect
            if (s.part == 0) curPage = s.page
            if (guard.enter(c.id, android.os.SystemClock.elapsedRealtime()) && s.part > 0) {
                KomikReadMarks.mark(src, id, c.id)
                if (isLocal) com.ninonime.app.data.komik.KomikDownloads.noteOpened(c.id)
            }
            if (!guard.ahead(s.part)) return@collect
            val moved = s.part > 0 && noted[0] != c.id
            noted[0] = c.id
            if (moved) {
                KomikReader.setLastChapterId(src, id, c.id)
                chain.parts.getOrNull(s.part - 1)?.let { KomikReader.savePos(src, id, it.id, it.total, it.total) }      // selesai: dibuka lagi nanti dari awal
            }
            KomikReader.savePos(src, id, c.id, s.page, c.total)
            if (isLocal) {
                if (c.total > 0 && s.page >= c.total) com.ninonime.app.data.komik.KomikDownloads.noteFinished(c.id)
            } else {
                val name = labelOf(c.id)
                KomikReader.saveTotal(src, id, name, c.total)
                if (x != null) { KomikReader.noteRead(src, id, x.title, x.cover, name, s.page); if (moved) KomikReader.flush() }
            }
        }
    }
    // EXP baca mode Scroll: kartu pembatasnya sudah terlihat dan chapternya dibaca paling sedikit 15 detik, sekali per chapter selama pembaca terbuka
    var endSeen by remember(runKey) { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(runKey, chained) {
        if (!chained) return@LaunchedEffect
        snapshotFlow { ReaderStrip.dividers(list.layoutInfo.visibleItemsInfo.map { it.key }) }.collect { ids -> ids.forEach(guard::reachedEnd); endSeen = ids }
    }
    LaunchedEffect(runKey, chained, chId, endSeen, resumed) {
        if (!chained || !resumed) return@LaunchedEffect
        if (isLocal) { endSeen.forEach { com.ninonime.app.data.komik.KomikDownloads.noteFinished(it) }; return@LaunchedEffect }
        delay(guard.payIn(chId, android.os.SystemClock.elapsedRealtime()) ?: return@LaunchedEffect)
        if (guard.pay(chId)) sc.launch {
            KomikReader.award(src, id, label)
            runCatching { com.ninonime.app.data.Account.refreshProfile() }
            runCatching { com.ninonime.app.data.Exp.refresh() }
        }
    }
    // akhir chapter terlihat (gulir: item penutup; slide: halaman penutup)
    var endVisible by remember(chId) { mutableStateOf(false) }
    LaunchedEffect(set, slide, chained) {
        val s = set ?: return@LaunchedEffect
        if (slide || chained) return@LaunchedEffect
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index == s.images.size }.collect { endVisible = it }
    }
    // EXP baca mode Slide: akhir chapter terlihat dan chapter sudah terbuka ≥ 15 detik (tidak berlaku untuk lokal & 18+)
    LaunchedEffect(set, isLocal, isMature, chained) {
        if (set == null || chained) return@LaunchedEffect
        // waktu chapter dibuka dicatat SAAT chapter selesai dimuat (bukan saat akhir terlihat): 15 dtk dihitung sejak dibuka,
        // jadi yang membaca ≥ 15 dtk langsung dapat EXP begitu sampai akhir (sebelumnya menunggu 15 dtk LAGI setelah akhir)
        val opened = System.currentTimeMillis()
        snapshotFlow { endVisible }.first { it }
        if (isLocal) {
            com.ninonime.app.data.komik.KomikDownloads.noteFinished(chId)
            return@LaunchedEffect
        }
        if (isMature) return@LaunchedEffect
        val left = 15_500L - (System.currentTimeMillis() - opened)
        if (left > 0) delay(left)
        if (!guard.pay(chId)) return@LaunchedEffect
        KomikReader.award(src, id, label)
        // EXP dihitung server (trigger read_log): segarkan profil & EXP supaya angka di layar ikut naik
        runCatching { com.ninonime.app.data.Account.refreshProfile() }
        runCatching { com.ninonime.app.data.Exp.refresh() }
    }
    /** Buka chapter [c] sebagai awal gulungan yang baru. */
    fun goChapter(c: String?) {
        if (c == null || (c == chId && c == startId)) return
        KomikReader.flush(); startAt = 0; hintUsed = true
        if (c == startId) run++ else startId = c
    }
    /** Ambil ulang chapter yang sedang dibaca dari situsnya, di halaman yang sama. */
    fun reload() { startAt = if (total > 0) page else 0; forceId = chId; startId = chId; run++ }
    // lanjut otomatis ke chapter berikutnya setelah akhir chapter terlihat selama N detik
    var autoLeft by remember(chId) { mutableIntStateOf(0) }
    var autoNextCancelled by remember(chId) { mutableStateOf(false) }
    val autoProg = remember(chId) { androidx.compose.animation.core.Animatable(0f) }
    var shareFor by remember { mutableStateOf<Int?>(null) }
    var sharePart by remember { mutableStateOf<StripPart?>(null) }
    val autoRunning = !chained && endVisible && autoNext > 0 && next != null && !autoNextCancelled && !menu && !chSheet && shareFor == null
    LaunchedEffect(chId, autoRunning, autoNext, next?.id) {
        if (autoRunning && next != null) {
            autoLeft = autoNext
            autoProg.snapTo(0f)
            autoProg.animateTo(1f, tween(autoNext * 1000, easing = androidx.compose.animation.core.LinearEasing))
            autoLeft = 0
            goChapter(next.id)
        } else {
            autoLeft = 0
            autoProg.snapTo(0f)
        }
    }
    // gulir otomatis (mode gulir):
    // - Ketuk tombol melayang Pause -> jeda manual (autoScrollManualPaused = true) + langsung tampilkan panel menu/overlay (ui = true)
    // - Ketuk Play -> lanjutkan gulir + sembunyikan overlay (ui = false)
    // - Tahan/sentuh layar atau gulir manual -> jeda sementara selama jari menempel (ikon jadi Play), lepas jari -> otomatis lanjut lagi (ikon kembali Pause)
    var readerTouching by remember { mutableStateOf(false) }
    var autoScrollManualPaused by remember(runKey, autoScroll) { mutableStateOf(false) }
    val autoScrollHoldPaused = readerTouching || list.isScrollInProgress
    val autoScrollPaused by androidx.compose.runtime.rememberUpdatedState(
        autoScrollManualPaused || autoScrollHoldPaused || menu || chSheet || shareFor != null || talk != null || zoom.on
    )
    LaunchedEffect(runKey, firstSet == null, slide, autoScroll) {
        if (firstSet == null || slide || autoScroll <= 0) return@LaunchedEffect
        val perSec = listOf(0f, 60f, 130f, 240f)[autoScroll.coerceIn(0, 3)] * ctx.resources.displayMetrics.density
        var last = androidx.compose.runtime.withFrameNanos { it }
        var wasPaused = false
        while (true) {
            if (autoScrollPaused) {
                wasPaused = true
                kotlinx.coroutines.delay(45)
                last = androidx.compose.runtime.withFrameNanos { it }
                continue
            }
            if (wasPaused) {
                wasPaused = false
                kotlinx.coroutines.delay(180)
                if (autoScrollPaused) {
                    wasPaused = true
                    continue
                }
                last = androidx.compose.runtime.withFrameNanos { it }
            }
            val now = androidx.compose.runtime.withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
            last = now
            if (dt > 0f && list.canScrollForward) list.scrollBy(perSec * dt)
        }
    }
    // gulir ≈ 70 px → bilah hilang sendiri (bila "Sembunyikan menu otomatis" aktif)
    val hideOnScroll = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            var acc = 0f
            var shownAt = 0L
            override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                if (source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput && autoHideNow && uiNow) {
                    if (System.currentTimeMillis() - uiShownAt < 900) { acc = 0f; return Offset.Zero }
                    acc += kotlin.math.abs(available.y)
                    if (acc > 90f) { acc = 0f; ui = false }
                } else if (!uiNow) acc = 0f
                return Offset.Zero
            }
        }
    }

    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    fun sharePage(n: Int) { sharePart = chain.parts.getOrNull(part); shareFor = n }
    /** Bagikan di kartu pembatas: judul, nomor chapter, dan tautannya. Chapter unduhan memakai tautan komik aslinya. */
    var sharing by remember { mutableStateOf(false) }
    fun shareChapter(cid: String) {
        if (sharing) return
        val c = chapters.firstOrNull { it.id == cid }; val title = displayTitle; val name = labelOf(cid)
        val what = when {
            c == null -> null
            isLocal -> com.ninonime.app.data.komik.KomikDownloads.findSaved(id)?.let { ComicLink.share(it.src, it.id, c.copy(id = ""), emptyList(), KOMIK_OPEN_IDS) }
            else -> ComicLink.share(src, id, c, chapters, KOMIK_OPEN_IDS)
        }
        sharing = true
        sc.launch {
            try { shareChapterText(ctx, ComicLink.text(title, name, what?.let { com.ninonime.app.data.komik.ChapterShare.url(it) })) } finally { sharing = false }
        }
    }
    fun longSharePage(n: Int) {
        if (!lpShare || menu || chSheet || shareFor != null || zoom.on || set == null || total <= 0) return
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        sharePage(n.coerceIn(1, total))
    }
    val onLongShareScroll by androidx.compose.runtime.rememberUpdatedState { longSharePage(spot.page) }
    BackHandler { if (menu) menu = false else exit() }

    val backdropLayer = rememberGraphicsLayer()
    val backdrop = remember { Backdrop(backdropLayer) }
    CompositionLocalProvider(LocalBackdrop provides backdrop) {
    Box(Modifier.fillMaxSize().background(Color(0xFF05080D))) {
        val s = set
        val tail = when { !chained -> StripTail.NONE; nextUp != null -> StripTail.NEXT; else -> StripTail.END }
        val rows = remember(chain.parts, tail) { ReaderStrip.rows(chain.parts, tail) }
        val partStart = ReaderStrip.first(chain.parts, part)
        val shownErr = err ?: detailErr
        when {
            shownErr != null -> Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(Nn.Red.copy(alpha = 0.16f)).border(1.dp, Nn.Red.copy(alpha = 0.5f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(NnIcons.get("info", 2f), null, tint = Nn.RedT, modifier = Modifier.size(22.dp))
                }
                Text("Chapter tidak bisa dibuka", color = Nn.Tx, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                Text(cleanReaderError(shownErr), color = Nn.Mu, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, bottom = 18.dp))
                Text("Coba Lagi", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Nn.Red).clickable { if (startId == KomikResume.AUTO) detailTick++ else reload() }.padding(horizontal = 24.dp, vertical = 12.dp))
            }
            s == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LoadingDots()
                    Text("Memuat halaman…", color = Nn.Mu, fontSize = 13.sp, modifier = Modifier.padding(top = 16.dp))
                }
            }
            slide -> androidx.compose.runtime.key(chId, wide) { SlideReader(
                wide, s, src, displayTitle, backdrop, onRatio, label, startPage = curPage, rtl = rtl, ui = ui, onUi = { ui = it }, autoHide = autoHide, zoom = zoom, onLongPage = { longSharePage(it) },
                liked = chLiked, likeCount = chLikeCount, onToggleLike = { toggleChLike() },
                autoLeft = autoLeft, autoProgress = autoProg.value, autoCancelled = autoNextCancelled, onCancelAuto = { autoNextCancelled = true }, nextCh = next?.ch, onNext = { goChapter(next?.id) }, onBack = { exit() }, onSettings = { menu = !menu }, onReload = { reload() }, onChapters = { chSheet = true }, onPage = { slidePage = it; slideReported = true }, onEnd = { endVisible = it },
            ) }
            else -> LazyColumn(
                Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val ev = awaitPointerEvent(PointerEventPass.Initial)
                                readerTouching = ev.changes.any { it.pressed }
                            }
                        }
                    }
                    .zoomable(zoom)
                    .pointerInput(Unit) { detectQuickTaps(onTap = { if (!zoom.on) ui = !ui }, onDoubleTap = { o -> sc.launch { zoom.toggle(o) } }, onLongPress = { onLongShareScroll() }) }
                    .zoomLayer(zoom).backdropSource(backdrop).nestedScroll(hideOnScroll),
                state = list, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = side),
            ) {
                items(rows, key = { it.key }, contentType = { it::class }) { row ->
                    when (row) {
                        is StripRow.PageItem -> PageImage(row.url, row.ref, src, row.index + 1, onRatio = onRatio)
                        is StripRow.ChapterDividerItem -> if (isMature) {
                            EndOfChapter(label, next?.ch, showLike = false, backLabel = "Kembali ke detail 18+", liked = chLiked, likeCount = chLikeCount, onToggleLike = { toggleChLike() }, autoLeft = autoLeft, autoProgress = autoProg.value, autoCancelled = autoNextCancelled, onCancelAuto = { autoNextCancelled = true }, onNext = { goChapter(next?.id) }, onBack = { exit() })
                        } else {
                            val at = remember(chapters, row.chapterId) { chapters.indexOfFirst { it.id == row.chapterId } }
                            val after = if (at > 0) chapters[at - 1] else null
                            val here = remember(chapters, row.chapterId, com.ninonime.app.data.Supa.session?.userId) { roomOf(row.chapterId) }
                            ChapterDivider(
                                labelOf(row.chapterId), here, after, after?.let { labelOf(it.id) }.orEmpty(), d?.cover.orEmpty(), src, displayTitle,
                                // baris sesudah kartu ini: halaman pertama chapter berikutnya, atau tanda sedang disiapkan
                                onNext = { sc.launch { list.animateScrollToItem(ReaderStrip.divider(chain.parts, row.part) + 1) } },
                                onComments = { talk = here },
                                sharing = sharing, onShare = { shareChapter(row.chapterId) },
                            )
                        }
                        is StripRow.LoadingNextItem -> NextChapterLoading(nextUp?.let { labelOf(it.id) }.orEmpty(), chain.nextError) { chain.retry() }
                        is StripRow.EndOfComicItem -> EndOfComic(
                            last = chapters.any { it.id == row.afterId }, sub = if (isLocal) "Tidak ada chapter lain yang tersimpan sesudah ini." else "Belum ada chapter baru sesudah ini.",
                            backLabel = if (isLocal) "Kembali ke unduhan" else "Kembali ke info komik", onBack = { exit() },
                        )
                    }
                }
            }
        }

        if (!slide && s != null && err == null && total > 0) FastScrollBar(list, partStart, total, page)

        // ---- bilah atas (gulir): seluruh kapsul terkunci tinggi 46.dp agar garis atas & bawah rata sempurna ----
        Scrim(ui && !slide, true, 190.dp)
        AnimatedVisibility(
            ui && !slide, Modifier.align(Alignment.TopCenter),
            enter = fadeIn(tween(120)) + slideInVertically(SpringIn) { -it / 2 }, exit = fadeOut(tween(280, delayMillis = 100, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + slideOutVertically(tween(340, delayMillis = 100, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { -it / 2 },
        ) {
            Box(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility).padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 26.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassRound("back", "Kembali", size = 46) { exit() }
                    ReaderTitle(displayTitle, label) { if (chapters.isNotEmpty()) chSheet = true }
                    GlassRound("refresh", "Muat ulang chapter", size = 46) { if (startId == KomikResume.AUTO) detailTick++ else reload() }
                    GlassRound("dots", "Pengaturan baca", size = 46) { menu = !menu }
                }
            }
        }

        // ---- tombol melayang Pause / Play gulir otomatis (naik mulus ke atas seek bar saat panel menu tampil) ----
        val showAutoFab = !slide && s != null && shownErr == null && autoScroll > 0 && !zoom.on && shareFor == null
        val autoFabBottom by androidx.compose.animation.core.animateDpAsState(
            targetValue = if (!ui) 22.dp else if (wide) 90.dp else 148.dp,
            animationSpec = tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            label = "autoFabB",
        )
        AnimatedVisibility(
            visible = showAutoFab,
            modifier = Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility).padding(end = 14.dp, bottom = autoFabBottom),
            enter = fadeIn(tween(180)) + androidx.compose.animation.scaleIn(tween(180), initialScale = 0.85f),
            exit = fadeOut(tween(160)) + androidx.compose.animation.scaleOut(tween(160), targetScale = 0.85f),
        ) {
            val pausedVisual = autoScrollManualPaused || autoScrollHoldPaused
            Row(
                Modifier
                    .height(46.dp)
                    .liquidGlass(CircleShape, if (pausedVisual) Color(0xFF2C2F36) else Color(0xFF4A181D), alpha = 0.92f)
                    .border(1.dp, if (pausedVisual) Color(0x2EFFFFFF) else Color(0x88E0242B), CircleShape)
                    .clickable(remember { MutableInteractionSource() }, null) {
                        if (!autoScrollManualPaused) {
                            autoScrollManualPaused = true
                            ui = true
                        } else {
                            autoScrollManualPaused = false
                            ui = false
                        }
                    }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    NnIcons.get(if (pausedVisual) "play" else "pause", 2.2f),
                    contentDescription = if (pausedVisual) "Lanjutkan gulir otomatis" else "Jeda gulir otomatis",
                    tint = if (pausedVisual) Nn.Tx else Nn.RedT,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    "${autoScroll}x",
                    color = if (pausedVisual) Nn.Tx else Nn.RedT,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        // ---- bilah bawah (gulir): gradien + pegas ----
        Scrim(ui && set != null && !slide, false, 230.dp)
        AnimatedVisibility(
            ui && set != null && !slide, Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(120)) + slideInVertically(SpringIn) { it / 2 }, exit = fadeOut(tween(280, delayMillis = 100, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + slideOutVertically(tween(340, delayMillis = 100, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { it / 2 },
        ) {
            ReaderDock(
                page, total, prev != null, next?.ch, onSeek = { p -> sc.launch { list.scrollToItem(partStart + (p - 1).coerceIn(0, (total - 1).coerceAtLeast(0))) } },
                onPrev = { goChapter(prev?.id) }, onNext = { goChapter(next?.id) }, onHome = { exit() },
                like = if (isLocal || isMature) null else ({ ReaderLikeBtn(chLiked, chLikeCount, size = 48) { toggleChLike() } }),
                comments = if (room == null) null else ({ ReaderTalkBtn(room.comments) { talk = room } }),
            )
        }

        // ---- menu pengaturan (gaya kaca cair dengan blur lembut sedikit tembus halaman komik) ----
        val menuDim by androidx.compose.animation.animateColorAsState(if (menu) Color(0x3D000000) else Color.Transparent, tween(if (menu) 200 else 300), label = "menuDim")
        Box(Modifier.fillMaxSize().background(menuDim).then(if (menu) Modifier.pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(requireUnconsumed = false); d.consume(); menu = false; waitForUpOrCancellation() } } else Modifier))
        AnimatedVisibility(
            menu, Modifier.align(if (slide) Alignment.BottomEnd else Alignment.TopEnd),
            enter = fadeIn(tween(160)) + androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(0.8f, 420f), initialScale = 0.88f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, if (slide) 1f else 0f)),
            exit = fadeOut(tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + androidx.compose.animation.scaleOut(tween(340, easing = androidx.compose.animation.core.FastOutSlowInEasing), targetScale = 0.9f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, if (slide) 1f else 0f)),
        ) {
            ReaderMenu(
                Modifier.then(if (slide) Modifier.windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility).padding(end = 12.dp, bottom = 96.dp) else Modifier.windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility).padding(end = 12.dp, top = 8.dp + 52.dp + 10.dp, bottom = 12.dp)),
                mode, rtl, longStrip, label, autoHide, lpShare, full, autoScroll, if (chained) null else autoNext,
                onMode = { m ->
                    // ke Slide dari chapter sambungan: Slide memegang satu chapter, jadi mulai dari yang sedang dibaca di halaman yang sama
                    if (m == "slide" && chained && chId != startId) { startAt = page; hintUsed = true; startId = chId }
                    KomikSettings.set("mode", KomikSettings.readMode, m)
                },
                onDir = { r -> rtl = r; prefs.edit().putString("nk_read_dir", if (r) "rtl" else "ltr").apply() },
                onShare = { menu = false; sharePage(page) },
                onChapters = { menu = false; chSheet = true },
                onLongPress = { K.set("longshare", K.longShare, it) },
                onAutoHide = { K.set("autohide", K.autoHide, it) },
                onFull = { K.set("screen", K.screen, if (it) "full" else "std") },
                onAutoScroll = { K.set("autoscroll", K.autoScroll, if (it == 0) "off" else it.toString()) },
                onAutoNext = { K.set("autonext", K.autoNext, if (it == 0) "off" else it.toString()) },
            )
        }
        // saat menu terbuka bilah status HP ikut muncul: latarnya hitam transparan supaya ikon tetap terbaca
        // mode standar: bilah status HP selalu tampak dengan latar hitam pekat. Fullscreen: hitam transparan, muncul & hilang bersama panel
        val barsShown = !(full && !ui && !menu && !chSheet && talk == null)
        // fullscreen: saat panel muncul bilah status TANPA latar; latar hitam transparan hanya saat bilah ditarik manual (panel tersembunyi)
        val pulled = full && !barsShown && WindowInsets.statusBars.getTop(androidx.compose.ui.platform.LocalDensity.current) > 0
        androidx.compose.animation.AnimatedVisibility(!full || pulled, Modifier.align(Alignment.TopCenter), enter = fadeIn(tween(160)), exit = fadeOut(tween(220))) {
            Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(if (full) Color(0x99000000) else Color.Black))
        }
        // pilih bagian = lapisan penuh di atas pembaca (paling atas)
        val shareOf = sharePart
        val shareN = shareFor
        if (shareN != null && shareOf != null) KomikShareFlow(shareOf.set.images, shareOf.set.ref, shareN, d?.title.orEmpty(), labelOf(shareOf.id)) { shareFor = null }
        // komentar chapter: lapisan penuh, posisi baca di bawahnya tidak berubah
        val talkLast = remember { arrayOfNulls<ChapterRoom>(1) }
        talk?.let { talkLast[0] = it }
        AnimatedVisibility(talk != null, enter = fadeIn(tween(160)) + slideInVertically(tween(260)) { it / 6 }, exit = fadeOut(tween(160)) + slideOutVertically(tween(220)) { it / 6 }) {
            talkLast[0]?.let { r -> ChapterComments(r, displayTitle, d?.cover.orEmpty()) { talk = null } }
        }
    }
    }
    if (chSheet) ChapterSheet(chapters, chId, onPick = { c -> chSheet = false; goChapter(c) }, onClose = { chSheet = false })
}

/** Menu "Mode baca": kartu kaca semi-transparan dengan blur lembut sedikit tembus ke latar manga; teks & kontrol tetap kontras. */
@Composable
private fun ReaderMenu(
    modifier: Modifier, mode: String, rtl: Boolean, longStrip: Boolean, label: String, autoHide: Boolean, longPress: Boolean, full: Boolean, autoScroll: Int, autoNext: Int?,
    onMode: (String) -> Unit, onDir: (Boolean) -> Unit, onShare: () -> Unit, onChapters: () -> Unit, onAutoHide: (Boolean) -> Unit, onLongPress: (Boolean) -> Unit,
    onFull: (Boolean) -> Unit, onAutoScroll: (Int) -> Unit, onAutoNext: (Int) -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    val groupShape = RoundedCornerShape(16.dp)
    Column(
        modifier.then(if (com.ninonime.app.ui.screens.isWideWindow()) Modifier.width(360.dp) else Modifier.fillMaxWidth(0.86f)).heightIn(max = 640.dp)
            .shadow(20.dp, shape, ambientColor = Color(0x66000000), spotColor = Color(0x80000000))
            .menuGlassCard(shape)
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        MenuCap("MODE BACA")
        // tombol yang sedang aktif tidak bisa ditekan lagi; strip panjang (manhwa/manhua) mengunci keduanya di Scroll
        val shown = if (longStrip) "scroll" else mode
        MenuSeg(
            listOf("scroll" to "Scroll", "slide" to "Slide"), shown, Modifier.fillMaxWidth().height(44.dp),
            icons = mapOf("scroll" to KomikIcons.get("sortDown"), "slide" to KomikIcons.get("swap")),
            disabled = if (longStrip) setOf("scroll", "slide") else setOf(shown),
            onBlocked = { if (longStrip && it == "slide") NnToast.show("Manhwa dan manhua hanya bisa dibaca dengan Scroll.") },
        ) { onMode(it) }
        if (mode == "slide" && !longStrip) {
            MenuSeg(listOf("ltr" to "Ki → Ka", "rtl" to "Ka → Ki"), if (rtl) "rtl" else "ltr", Modifier.fillMaxWidth().height(38.dp)) { onDir(it == "rtl") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MenuBtn("Chapter", "list", label, Modifier.weight(1f), onChapters)
            MenuBtn("Share", "send", null, Modifier.weight(1f), onShare)
        }
        MenuCap("BACAAN", Modifier.padding(top = 2.dp))
        Column(
            Modifier.fillMaxWidth()
                .clip(groupShape)
                .background(Color(0x54242A36))
                .border(0.75.dp, Color(0x22FFFFFF), groupShape),
        ) {
            MenuRow("Sembunyikan menu otomatis") { MenuSwitch(autoHide, onAutoHide) }
            MenuDivider()
            MenuRow("Tekan lama untuk bagikan") { MenuSwitch(longPress, onLongPress) }
            MenuDivider()
            MenuRow("Gulir otomatis") { MenuSeg(listOf("0" to "OFF", "1" to "1x", "2" to "2x", "3" to "3x"), autoScroll.toString(), Modifier.height(32.dp), compact = true, padH = 9.dp) { onAutoScroll(it.toInt()) } }
            MenuDivider()
            MenuRow("Layar") { MenuSeg(listOf("std" to "Standar", "full" to "Fullscreen"), if (full) "full" else "std", Modifier.height(32.dp), compact = true, padH = 12.dp) { onFull(it == "full") } }
            if (autoNext != null) MenuDivider()             // mode Scroll menyambung sendiri, jadi pilihan ini tidak tampil
            if (autoNext != null) Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Lanjut otomatis", color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                MenuSeg(listOf("0" to "OFF", "1" to "1 dtk", "2" to "2 dtk", "3" to "3 dtk", "5" to "5 dtk"), autoNext.toString(), Modifier.fillMaxWidth().height(36.dp), compact = true, padH = 4.dp, fillItems = true) { onAutoNext(it.toInt()) }
            }
        }
    }
}

@Composable
private fun MenuBtn(text: String, icon: String, sub: String?, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val ic = NnIcons.get(icon, 2f)
    Row(
        modifier.height(44.dp).clip(shape).background(Color(0x54242A36)).border(1.dp, Color(0x28FFFFFF), shape).clickable(onClick = onClick).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(ic, null, tint = Color(0xFFFF5A5F), modifier = Modifier.size(18.dp))
        Text("  $text", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        if (sub != null) Text(" $sub", color = Color(0xFFB4BAC6), fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun MenuRow(label: String, trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 8.dp))
        trailing()
    }
}

@Composable
private fun MenuDivider() { Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x1FFFFFFF))) }

/** Saklar gaya pil dengan morph: ibu jari meregang ke arah tujuan (tepi depan cepat, tepi belakang menyusul) lalu menyusut; jalur berubah warna halus. */
@Composable
private fun MenuSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    val d = androidx.compose.ui.platform.LocalDensity.current
    val pad = with(d) { 4.dp.toPx() }; val thumb = with(d) { 22.dp.toPx() }; val trackW = with(d) { 52.dp.toPx() }
    val offL = pad; val onL = trackW - pad - thumb
    val l = remember { androidx.compose.animation.core.Animatable(if (on) onL else offL) }
    val r = remember { androidx.compose.animation.core.Animatable((if (on) onL else offL) + thumb) }
    LaunchedEffect(on) {
        val tl = if (on) onL else offL; val tr = tl + thumb
        val fwd = tl >= l.value
        val lead = androidx.compose.animation.core.spring<Float>(0.8f, 520f)
        val trail = androidx.compose.animation.core.spring<Float>(0.8f, 300f)
        launch { l.animateTo(tl, if (fwd) trail else lead) }
        launch { r.animateTo(tr, if (fwd) lead else trail) }
    }
    val bg by androidx.compose.animation.animateColorAsState(if (on) Color(0xFFD92027) else Color(0x7A484E5C), tween(220), label = "swBg")
    Box(Modifier.size(width = 52.dp, height = 30.dp).clip(CircleShape).background(bg).clickable(remember { MutableInteractionSource() }, null) { onChange(!on) }) {
        Box(
            Modifier.offset { androidx.compose.ui.unit.IntOffset(l.value.roundToInt(), ((with(d) { 30.dp.toPx() } - thumb) / 2f).roundToInt()) }
                .width(with(d) { (r.value - l.value).coerceAtLeast(0f).toDp() }).height(22.dp).clip(CircleShape).background(Color.White),
        )
    }
}

/** Segmen dengan morph (kapsul merah meregang ke pilihan baru). [compact] = lebar mengikuti isi, selain itu membagi rata. */
@Composable
private fun MenuSeg(
    items: List<Pair<String, String>>, cur: String, modifier: Modifier, icons: Map<String, androidx.compose.ui.graphics.vector.ImageVector> = emptyMap(),
    compact: Boolean = false, padH: androidx.compose.ui.unit.Dp = 8.dp, fillItems: Boolean = false,
    disabled: Set<String> = emptySet(), onBlocked: (String) -> Unit = {}, onPick: (String) -> Unit,
) {
    val track = rememberMorphTrack()
    val sel = items.indexOfFirst { it.first == cur }.coerceAtLeast(0)
    val inner = RoundedCornerShape(if (compact) 14.dp else 12.dp)
    val outerShape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .clip(outerShape)
            .background(if (compact) Color(0x4D0D1119) else Color(0x54242A36))
            .border(0.75.dp, Color(0x1CFFFFFF), outerShape)
            .padding(if (compact) 2.dp else 4.dp),
    ) {
        MorphPill(track, sel, Color(0xFFD92027), if (compact) 14.dp else 12.dp)
        Row(if (compact && !fillItems) Modifier.fillMaxHeight() else Modifier.fillMaxSize()) {
            items.forEachIndexed { i, (k, label) ->
                val on = k == cur
                val tx = androidx.compose.ui.graphics.lerp(Color(0xFFB5B9C4), Color.White, track.cover(i))
                val m = (if (!compact || fillItems) Modifier.weight(1f) else Modifier).fillMaxHeight().track(track, i).clip(inner)
                    .graphicsLayer { this.alpha = if (k in disabled && !on) 0.4f else 1f }
                    .clickable(remember { MutableInteractionSource() }, null) { if (k in disabled) onBlocked(k) else onPick(k) }
                    .padding(horizontal = if (compact && !fillItems) padH else 4.dp)
                Row(m, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    val ic = icons[k]
                    if (ic != null) Icon(ic, null, tint = tx, modifier = Modifier.size(17.dp))
                    Text((if (ic != null) "  " else "") + label, color = tx, fontSize = if (compact) 12.sp else 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun MenuCap(t: String, modifier: Modifier = Modifier) { Text(t, color = Color(0xFFC8CDD8), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, modifier = modifier.padding(start = 2.dp)) }

/** Daftar chapter (ketuk untuk pindah), chapter yang sedang dibaca ditandai. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChapterSheet(chapters: List<com.ninonime.app.data.komik.KomikChapter>, curId: String, onPick: (String) -> Unit, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val now = remember(chapters) { System.currentTimeMillis() }
    val shown = remember(chapters, q) { if (q.isBlank()) chapters else chapters.filter { it.ch.contains(q.trim(), true) || it.title.contains(q.trim(), true) } }
    ModalBottomSheet(onDismissRequest = onClose, containerColor = Color(0xFF121826), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
            Text("Daftar chapter", color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            androidx.compose.foundation.text.BasicTextField(
                q, { q = it }, singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(color = Nn.Tx, fontSize = 14.sp), cursorBrush = androidx.compose.ui.graphics.SolidColor(Nn.Red),
                modifier = Modifier.padding(vertical = 12.dp).fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
                decorationBox = { inner -> com.ninonime.app.ui.common.FieldBox { if (q.isEmpty()) Text("Cari nomor atau judul chapter…", color = Nn.Mu, fontSize = 14.sp); inner() } },
            )
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                items(shown.size, key = { i -> "${shown[i].id}_$i" }) { i ->
                    val c = shown[i]; val on = c.id == curId
                    val ago = com.ninonime.app.data.komik.KomikTime.ago(c.at, now)
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) Color(0x22E0242B) else Color.Transparent).clickable { onPick(c.id) }.padding(horizontal = 12.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(buildString { append(if (c.ch.isNotEmpty()) "Chapter ${c.ch}" else "Chapter"); if (c.title.isNotEmpty()) append(" · ").append(c.title) }, color = if (on) Nn.RedT else Nn.Tx, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (ago.isNotEmpty()) Text(ago, color = Nn.Tx.copy(alpha = 0.6f), fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
internal fun GlassRound(icon: String, desc: String, enabled: Boolean = true, size: Int = 44, onClick: () -> Unit) {
    Box(
        Modifier.size(width = (size + 10).dp, height = size.dp).liquidGlass(RoundedCornerShape(20.dp), Color(0xFF2C2F36), alpha = 0.92f)
            .clickable(remember { MutableInteractionSource() }, null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(NnIcons.get(icon, 2.2f), desc, tint = if (enabled) Nn.Tx else Nn.Mu.copy(alpha = 0.4f), modifier = Modifier.size(20.dp)) }
}

/** Tombol Like chapter di bar kontrol pembaca (serasi dengan LikeBtn di KomikDetail). */
@Composable
private fun ReaderLikeBtn(on: Boolean, count: Int, size: Int = 44, onClick: () -> Unit) {
    Row(
        Modifier
            .height(size.dp)
            .widthIn(min = (size + 6).dp)
            .liquidGlass(RoundedCornerShape(20.dp), if (on) Color(0xFF4A181D) else Color(0xFF2C2F36), alpha = 0.92f)
            .border(1.dp, if (on) Color(0x66E0242B) else Color(0x1FFFFFFF), RoundedCornerShape(20.dp))
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
            .padding(horizontal = if (count > 0) 12.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
    ) {
        com.ninonime.app.ui.common.ReactIcon(com.ninonime.app.ui.common.ReactKind.LIKE, on, KomikIcons.get("like"), "Suka chapter ini", Nn.RedT, Nn.Tx, 19.dp)
        if (count > 0) Text(
            if (count >= 1000) "%.1f rb".format(count / 1000.0) else count.toString(),
            color = if (on) Nn.RedT else Nn.Tx,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Tombol komentar chapter di bilah bawah, dengan jumlahnya. */
@Composable
private fun ReaderTalkBtn(count: Int, onClick: () -> Unit) {
    Row(
        Modifier.height(46.dp).widthIn(min = 54.dp).liquidGlass(RoundedCornerShape(20.dp), Color(0xFF2C2F36), alpha = 0.92f).border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(20.dp))
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick).padding(horizontal = if (count > 0) 12.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
    ) {
        Icon(NnIcons.get("msg", 2.2f), "Komentar chapter ini", tint = Nn.Tx, modifier = Modifier.size(19.dp))
        if (count > 0) Text(com.ninonime.app.data.komik.shortCount(count), color = Nn.Tx, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

/** Ringkasan galat muat gambar untuk ditampilkan: "HTTP 403", "TLS", "DNS", "Timeout", "Cleartext", atau nama jenis galatnya. */
internal fun pageErrorCode(t: Throwable?): String {
    var e: Throwable? = t
    while (e != null) {
        when (e) {
            is coil.network.HttpException -> return "HTTP ${e.response.code}"
            is javax.net.ssl.SSLException -> return "TLS"
            is java.net.UnknownHostException -> return "DNS"
            is java.net.SocketTimeoutException -> return "Timeout"
            is java.net.UnknownServiceException -> return "Cleartext"   // http:// ditolak kebijakan jaringan Android
            is java.net.ConnectException -> return "Koneksi ditolak"
        }
        e = e.cause
    }
    return t?.javaClass?.simpleName.orEmpty()
}

/** Bangun ImageRequest halaman komik dengan header Referer dinamis, ukuran decode konsisten, dan kunci cache bersih untuk prefetch & render. */
private fun buildPageImageRequest(
    ctx: android.content.Context,
    url: String,
    ref: String,
    src: String,
    saver: Boolean,
    crossfadeMs: Int,
    step: Int = 0,
): ImageRequest {
    val direct = KomikImg.direct(url)
    // urutan muat (sama dengan Ninokuu): 0 = cara langsung yang terbukti untuk host ini, 1 = cara langsung satunya
    // (tanpa/dengan Referer), 2 = lewat server ninokuu-api (cadangan terakhir, memakai kuota server)
    val proxy = if (step >= 2) KomikImg.proxyFor(url) else null
    val noRef = KomikImg.prefersNoRef(url) xor (step == 1)
    val cacheKey = cleanImageCacheKey(direct)
    val screenW = ctx.resources.displayMetrics.widthPixels.coerceAtLeast(720)
    val decodeW = if (saver) (screenW * 0.75f).toInt().coerceAtLeast(540) else screenW
    val memKey = if (saver) "sv|$cacheKey" else "hd|$cacheKey"
    val dynamicRef = if (src == com.ninonime.app.data.komik.DoujindesuSource.SOURCE_ID) {
        com.ninonime.app.data.komik.DoujindesuSource.referer
    } else {
        KomikImg.parts(url).second.ifEmpty { ref }
    }
    return ImageRequest.Builder(ctx)
        .data(proxy ?: direct)
        .apply {
            when {
                proxy != null -> Unit                       // Referer diurus server
                noRef -> {
                    addHeader(KomikImg.NO_REF_HEADER, "1")
                    addHeader("User-Agent", com.ninonime.app.data.source.SourceHttp.UA)
                }
                dynamicRef.isNotEmpty() -> {
                    addHeader("Referer", dynamicRef)
                    addHeader("User-Agent", com.ninonime.app.data.source.SourceHttp.UA)
                }
            }
        }
        .size(coil.size.Dimension(decodeW), coil.size.Dimension.Undefined)
        .memoryCacheKey(memKey)
        .diskCacheKey(cacheKey)
        .let { if (crossfadeMs <= 0) it.crossfade(false) else it.crossfade(crossfadeMs) }
        .build()
}

/**
 * Satu halaman: lebar penuh, tinggi mengikuti gambar; gambar di RAM tampil instan tanpa crossfade/kedipan gelap.
 * Auto-retry senyap hingga 2 kali bila terjadi error jaringan/timeout sementara sebelum menampilkan status gagal bersih.
 */
@Composable
private fun PageImage(url: String, ref: String, src: String, n: Int, fit: Boolean = false, align: Alignment = Alignment.Center, onRatio: (Float) -> Unit = {}) {
    val ctx = LocalContext.current
    val saver = KomikSettings.saver.value
    val scope = rememberCoroutineScope()
    var attempt by remember(url) { mutableIntStateOf(0) }
    var autoRetries by remember(url) { mutableIntStateOf(0) }
    var retryingSilent by remember(url) { mutableStateOf(false) }
    // cara muat (lihat buildPageImageRequest): 0 → 1 → 2 (server, hanya bila ada alamat bertanda tangan)
    var step by remember(url) { mutableIntStateOf(0) }
    val lastStep = remember(url) { if (KomikImg.proxyFor(url) != null) 2 else 1 }
    var errCode by remember(url) { mutableStateOf("") }

    androidx.compose.runtime.key(attempt) {
        val direct = KomikImg.direct(url)
        val cacheKey = cleanImageCacheKey(direct)
        val memKey = if (saver) "sv|$cacheKey" else "hd|$cacheKey"
        val memCached = remember(memKey, attempt) {
            coil.Coil.imageLoader(ctx).memoryCache?.get(coil.memory.MemoryCache.Key(memKey)) != null
        }
        val req = remember(url, ref, src, saver, attempt, memCached, step) {
            buildPageImageRequest(ctx, url, ref, src, saver, crossfadeMs = if (memCached) 0 else 120, step = step)
        }
        SubcomposeAsyncImage(
            req,
            contentDescription = "Halaman $n",
            modifier = if (fit) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
            contentScale = if (fit) ContentScale.Fit else ContentScale.FillWidth,
            alignment = align,
            onSuccess = { st ->
                retryingSilent = false
                if (step < 2) KomikImg.learn(url, KomikImg.prefersNoRef(url) xor (step == 1))
                val dr = st.result.drawable
                if (dr.intrinsicWidth > 0) onRatio(dr.intrinsicHeight.toFloat() / dr.intrinsicWidth)
            },
            onError = { st ->
                errCode = pageErrorCode(st.result.throwable)
                // 403/404/401: situs menolak cara ini → langsung cara berikutnya; selain itu (jaringan) ulang sekali dulu
                val refused = errCode.startsWith("HTTP 4")
                if (!retryingSilent && step < lastStep && (refused || autoRetries >= 1)) {
                    step++; autoRetries = 0; attempt++
                } else if (autoRetries < 2 && !retryingSilent) {
                    retryingSilent = true
                    val nextRetry = autoRetries + 1
                    scope.launch {
                        delay(nextRetry * 650L)
                        autoRetries = nextRetry
                        retryingSilent = false
                        attempt++
                    }
                }
            },
            loading = { PageSkeleton(if (fit) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(460.dp), pageNum = n) },
            error = {
                if (retryingSilent || autoRetries < 2 || step < lastStep) {
                    PageSkeleton(if (fit) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(460.dp), pageNum = n)
                } else {
                    Column(
                        (if (fit) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(300.dp)).background(Color(0xFF0B1018)).padding(horizontal = 24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.size(42.dp).clip(CircleShape).background(Nn.Red.copy(alpha = 0.16f)).border(1.dp, Nn.Red.copy(alpha = 0.5f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(NnIcons.get("info", 2f), null, tint = Nn.RedT, modifier = Modifier.size(20.dp))
                        }
                        Text("Gagal memuat halaman $n", color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                        // kode galat (HTTP 403, TLS, DNS, ...) + host gambar, supaya penyebabnya kelihatan tanpa logcat
                        if (errCode.isNotEmpty()) Text(errCode + KomikImg.hostOf(url).let { if (it.isEmpty()) "" else " · $it" }, color = Nn.Mu, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                        Text(
                            "Coba Lagi",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .padding(top = 12.dp)
                                .clip(CircleShape)
                                .background(Nn.Red)
                                .clickable {
                                    autoRetries = 0
                                    retryingSilent = false
                                    step = 0
                                    attempt++
                                }
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun EndOfChapter(label: String, nextCh: String?, showLike: Boolean = true, backLabel: String = "Kembali ke info komik", liked: Boolean, likeCount: Int, onToggleLike: () -> Unit, autoLeft: Int, autoProgress: Float, autoCancelled: Boolean, onCancelAuto: () -> Unit, onNext: () -> Unit, onBack: () -> Unit) {
    var shown by remember(label) { mutableStateOf(false) }
    LaunchedEffect(label) { shown = true }
    val enterA by androidx.compose.animation.core.animateFloatAsState(if (shown) 1f else 0f, tween(280, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "endA")
    val enterScale by androidx.compose.animation.core.animateFloatAsState(if (shown) 1f else 0.96f, tween(280, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "endS")
    val enterY by androidx.compose.animation.core.animateDpAsState(if (shown) 0.dp else 16.dp, tween(280, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "endY")
    val counting = autoLeft > 0 && !autoCancelled && nextCh != null
    val endMode = when {
        counting -> "auto"
        autoCancelled -> "cancelled"
        else -> "manual"
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 56.dp).navigationBarsPadding()
            .graphicsLayer { alpha = enterA; scaleX = enterScale; scaleY = enterScale; translationY = enterY.toPx() },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Akhir chapter $label", color = Nn.Mu, fontSize = 13.sp)
        if (showLike) Row(
            Modifier
                .clip(CircleShape)
                .background(if (liked) Color(0x33E0242B) else Color(0x99141B27))
                .border(1.dp, if (liked) Color(0x66E0242B) else Nn.Line, CircleShape)
                .clickable(onClick = onToggleLike)
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            com.ninonime.app.ui.common.ReactIcon(com.ninonime.app.ui.common.ReactKind.LIKE, liked, KomikIcons.get("like"), "Suka chapter ini", Nn.RedT, Nn.Tx, 18.dp)
            Text(
                if (liked) "Disukai" else "Suka chapter ini",
                color = if (liked) Nn.RedT else Nn.Tx,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
            if (likeCount > 0) Text(
                if (likeCount >= 1000) "%.1f rb".format(likeCount / 1000.0) else likeCount.toString(),
                color = if (liked) Nn.RedT else Nn.Soft,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                softWrap = false,
            )
        }
        if (nextCh != null) {
            AnimatedContent(
                targetState = endMode,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                label = "endAction",
            ) { mode ->
                if (mode == "auto") {
                    Box(
                        Modifier.fillMaxWidth().height(50.dp).clip(CircleShape)
                            .background(Color(0xFF4A1216))
                            .clickable(onClick = onCancelAuto),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.align(Alignment.CenterStart)
                                .fillMaxHeight()
                                .fillMaxWidth(autoProgress.coerceIn(0f, 1f))
                                .background(Nn.Red),
                        )
                        Text(
                            "Lanjut ke Chapter $nextCh... ketuk untuk batal",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                } else {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (mode == "cancelled") Text("Lanjut otomatis dibatalkan", color = Nn.Mu, fontSize = 12.sp)
                        Row(
                            Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(25.dp)).background(Nn.Red).clickable(onClick = onNext),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(KomikIcons.get(KomikIcons.READ, 2f), null, tint = Color.White, modifier = Modifier.size(19.dp))
                            Text("  Lanjut ke Chapter $nextCh", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            Text("Kamu sudah sampai di chapter terakhir", color = Nn.Soft, fontSize = 13.sp)
        }
        Text(backLabel, color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(14.dp)).border(1.dp, Nn.Line, RoundedCornerShape(14.dp)).clickable(onClick = onBack).padding(horizontal = 20.dp, vertical = 11.dp))
    }
}

/** Jalur posisi halaman: ketuk atau seret untuk loncat. */
@Composable
internal fun SeekTrack(page: Int, total: Int, onSeek: (Int) -> Unit, modifier: Modifier = Modifier) {
    var w by remember { mutableIntStateOf(1) }
    val seek by androidx.compose.runtime.rememberUpdatedState(onSeek)      // jumlah halamannya bisa sama di chapter lain: jangan memakai tujuan yang basi
    val frac = if (total > 1) (page - 1f) / (total - 1) else 1f
    fun at(x: Float): Int = if (total <= 1) 1 else (((x / w.coerceAtLeast(1)).coerceIn(0f, 1f)) * (total - 1)).roundToInt() + 1
    Canvas(
        modifier.height(44.dp).onSizeChanged { w = it.width }
            .pointerInput(total) { detectTapGestures { o -> seek(at(o.x)) } }
            .pointerInput(total) { detectHorizontalDragGestures { c, _ -> seek(at(c.position.x)) } },
    ) {
        val cy = size.height / 2f; val th = 4.dp.toPx()
        drawLine(Color(0x33FFFFFF), Offset(0f, cy), Offset(size.width, cy), th, StrokeCap.Round)
        drawLine(Nn.Red, Offset(0f, cy), Offset(size.width * frac, cy), th, StrokeCap.Round)
        drawCircle(Color.White, 8.dp.toPx(), Offset((size.width * frac).coerceIn(8.dp.toPx(), size.width - 8.dp.toPx()), cy))
    }
}

/**
 * Mode slide: halaman demi halaman memenuhi layar; hanya ada satu bilah di bawah (agak naik dari tepi) berisi
 * ⟵ kembali · « ‹ "n of total" › » · pengaturan, dengan gradien & animasi pegas. Ketuk sisi kiri = sebelumnya, sisi kanan = berikutnya,
 * tengah = tampil/sembunyikan bilah. Bilah hilang sendiri begitu halaman mulai digeser.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SlideReader(
    two: Boolean, s: KomikPageSet, src: String, title: String, backdrop: Backdrop, onRatio: (Float) -> Unit, label: String, startPage: Int, rtl: Boolean, ui: Boolean, onUi: (Boolean) -> Unit, autoHide: Boolean, zoom: Zoom, onLongPage: (Int) -> Unit,
    liked: Boolean, likeCount: Int, onToggleLike: () -> Unit,
    autoLeft: Int, autoProgress: Float, autoCancelled: Boolean, onCancelAuto: () -> Unit,
    nextCh: String?, onNext: () -> Unit, onBack: () -> Unit, onSettings: () -> Unit, onReload: () -> Unit, onChapters: () -> Unit, onPage: (Int) -> Unit, onEnd: (Boolean) -> Unit,
) {
    val sc = rememberCoroutineScope()
    val total = s.images.size
    var alone by remember(s) { mutableStateOf(emptySet<Int>()) }      // halaman mendatar, diketahui setelah gambarnya termuat
    val spreads = remember(s, two, alone) { PageSpread.build(total, two, alone) }
    val spreadsNow by androidx.compose.runtime.rememberUpdatedState(spreads)
    val pager = rememberPagerState(initialPage = PageSpread.at(spreads, startPage)) { spreads.size + 1 }
    var seen by remember { mutableIntStateOf(startPage.coerceIn(1, total.coerceAtLeast(1))) }
    var atEnd by remember { mutableStateOf(false) }
    LaunchedEffect(pager, spreads) {
        // pasangan halaman bisa berubah begitu ada halaman mendatar: tetap di halaman yang sedang dibaca
        val at = if (atEnd) spreads.size else PageSpread.at(spreads, seen)
        if (pager.currentPage != at) pager.scrollToPage(at)
        snapshotFlow { pager.currentPage }.collect { atEnd = it >= spreads.size; seen = spreads.getOrNull(it)?.last ?: total; onPage(seen); onEnd(atEnd) }
    }
    val autoHideNow by androidx.compose.runtime.rememberUpdatedState(autoHide)
    val uiNow by androidx.compose.runtime.rememberUpdatedState(ui)   // detektor ketuk dibuat sekali: jangan menangkap nilai ui yang basi
    val onLongPageNow by androidx.compose.runtime.rememberUpdatedState(onLongPage)
    LaunchedEffect(pager.currentPage) { zoom.reset() }
    LaunchedEffect(pager) { snapshotFlow { pager.isScrollInProgress }.collect { if (it && autoHideNow) onUi(false) } }
    fun go(i: Int) { sc.launch { pager.animateScrollToPage(i.coerceIn(0, spreadsNow.size)) } }
    val cur = pager.currentPage
    val shownPage = spreads.getOrNull(cur)?.let(PageSpread::label) ?: "$total"
    // sisi kiri/kanan layar: arah mengikuti "arah geser" (Ka → Ki membalik)
    val leftStep = if (rtl) 1 else -1
    Box(
        Modifier.fillMaxSize().background(Color(0xFF0B0B0B)).zoomable(zoom).pointerInput(rtl, total) {
            detectQuickTaps(onDoubleTap = { o -> sc.launch { zoom.toggle(o) } }, onLongPress = { o -> spreadsNow.getOrNull(pager.currentPage)?.let { r -> if (!zoom.on) onLongPageNow(if (o.x < size.width / 2f) r.last else r.first) } }) { o ->
                if (zoom.on) return@detectQuickTaps
                val f = o.x / size.width.coerceAtLeast(1)
                val fy = o.y / size.height.coerceAtLeast(1)
                when { !uiNow && (fy < 0.14f || fy > 0.86f) -> onUi(true); f < 0.28f -> go(pager.currentPage + leftStep); f > 0.72f -> go(pager.currentPage - leftStep); else -> onUi(!uiNow) }
            }
        },
    ) {
        val isLocalSlide = src == com.ninonime.app.data.komik.KomikDownloads.LOCAL_SRC
        val isMatureSlide = src == com.ninonime.app.data.komik.DoujindesuSource.SOURCE_ID
        HorizontalPager(pager, Modifier.fillMaxSize().zoomLayer(zoom).backdropSource(backdrop), userScrollEnabled = !zoom.on, reverseLayout = rtl, beyondViewportPageCount = 1, key = { spreads.getOrNull(it)?.let { r -> "p${r.first}" } ?: "akhir" }) { i ->
            val r = spreads.getOrNull(i)
            if (r != null) Row(Modifier.fillMaxSize()) {
                val pair = r.first != r.last
                // seperti buku manga: halaman yang lebih dulu selalu di kanan, apa pun arah gesernya; keduanya bertemu di tengah tanpa celah
                r.reversed().forEachIndexed { k, n ->
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        PageImage(s.images[n - 1], s.ref, src, n, fit = true, align = if (!pair) Alignment.Center else if (k == 0) Alignment.CenterEnd else Alignment.CenterStart) { h ->
                            onRatio(h); if (two && h < .95f && n !in alone) alone = alone + n
                        }
                    }
                }
            }
            else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { EndOfChapter(label, nextCh, showLike = !isLocalSlide && !isMatureSlide, backLabel = when { isLocalSlide -> "Kembali ke unduhan"; isMatureSlide -> "Kembali ke detail 18+"; else -> "Kembali ke info komik" }, liked = liked, likeCount = likeCount, onToggleLike = onToggleLike, autoLeft = autoLeft, autoProgress = autoProgress, autoCancelled = autoCancelled, onCancelAuto = onCancelAuto, onNext = onNext, onBack = onBack) }
        }
        // atas: tombol kembali + judul & chapter, diturunkan supaya tidak tertutup kamera depan / bilah status yang ditarik
        Scrim(ui, true, 190.dp)
        AnimatedVisibility(
            ui, Modifier.align(Alignment.TopCenter),
            enter = fadeIn(tween(120)) + slideInVertically(SpringIn) { -it / 2 }, exit = fadeOut(tween(280, delayMillis = 100, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + slideOutVertically(tween(340, delayMillis = 100, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { -it / 2 },
        ) {
            Box(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility).padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 26.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassRound("back", "Kembali ke info komik", size = 46) { onBack() }
                    ReaderTitle(title, label, onChapters)
                    if (!isLocalSlide && !isMatureSlide) ReaderLikeBtn(liked, likeCount, size = 46) { onToggleLike() }
                    GlassRound("refresh", "Muat ulang chapter", size = 46) { onReload() }
                    GlassRound("dots", "Pengaturan baca", size = 46) { onSettings() }
                }
            }
        }
        Scrim(ui, false, 190.dp)
        AnimatedVisibility(
            ui, Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(120)) + slideInVertically(SpringIn) { it / 2 }, exit = fadeOut(tween(280, delayMillis = 100, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + slideOutVertically(tween(340, delayMillis = 100, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { it / 2 },
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                SlideBar(shownPage, total, onFirst = { go(if (rtl) spreads.size else 0) }, onLeft = { go(cur + leftStep) }, onRight = { go(cur - leftStep) }, onLast = { go(if (rtl) 0 else spreads.size) })
            }
        }
    }
}

@Composable
private fun SlideBar(page: String, total: Int, onFirst: () -> Unit, onLeft: () -> Unit, onRight: () -> Unit, onLast: () -> Unit) {
    val tint = Color(0xFFD9D9D9)
    val shape = RoundedCornerShape(26.dp)
    val wide = com.ninonime.app.ui.screens.isWideWindow()
    Row(
        Modifier.windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility).padding(start = 12.dp, end = 12.dp, top = 30.dp, bottom = if (wide) 14.dp else 26.dp).then(if (wide) Modifier.width(400.dp) else Modifier.fillMaxWidth())
            .liquidGlass(shape, Color(0xFF2C2F36), alpha = 0.92f).height(54.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            BarGlyph(true, true, onFirst); BarGlyph(false, true, onLeft)
            Text(
                buildAnnotatedString { withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = Color.White)) { append(page) }; append(" of "); withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = Color.White)) { append("$total") } },
                color = tint, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 10.dp), maxLines = 1,
            )
            BarGlyph(false, false, onRight); BarGlyph(true, false, onLast)
        }
    }
}

/** Panah bilah slide digambar sendiri (bukan huruf) supaya tepat di tengah-tengah tinggi teks "8 of 37". */
@Composable
private fun BarGlyph(dbl: Boolean, left: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(width = 42.dp, height = 44.dp).clickable(remember { MutableInteractionSource() }, null, onClick = onClick), contentAlignment = Alignment.Center) {
        val sw = 2.4f; val cw = 5f; val gap = 5f
        val totalW = sw + cw + if (dbl) gap else 0f
        androidx.compose.foundation.Canvas(Modifier.size(width = totalW.dp, height = 13.dp)) {
            val h = size.height; val strokePx = sw.dp.toPx(); val cwPx = cw.dp.toPx()
            val path = androidx.compose.ui.graphics.Path()
            for (n in 0 until (if (dbl) 2 else 1)) {
                val o = strokePx / 2f + n * gap.dp.toPx()
                if (left) { path.moveTo(o + cwPx, strokePx / 2f); path.lineTo(o, h / 2f); path.lineTo(o + cwPx, h - strokePx / 2f) }
                else { path.moveTo(o, strokePx / 2f); path.lineTo(o + cwPx, h / 2f); path.lineTo(o, h - strokePx / 2f) }
            }
            drawPath(path, Color(0xFFD9D9D9), style = androidx.compose.ui.graphics.drawscope.Stroke(strokePx, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
    }
}
