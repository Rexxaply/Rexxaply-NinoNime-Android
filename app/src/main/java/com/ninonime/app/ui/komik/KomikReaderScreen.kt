@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.ninonime.app.ui.komik

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikDetail
import com.ninonime.app.data.komik.KomikError
import com.ninonime.app.data.komik.KomikImg
import com.ninonime.app.data.komik.KomikPageSet
import com.ninonime.app.data.komik.KomikReadMarks
import com.ninonime.app.data.komik.KomikReader
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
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
private fun glassEffect(): androidx.compose.ui.graphics.RenderEffect {
    val sat = android.graphics.ColorMatrix().apply { setSaturation(1.7f) }          // seperti backdrop-filter: saturate()
    val inner = android.graphics.RenderEffect.createColorFilterEffect(android.graphics.ColorMatrixColorFilter(sat))
    return android.graphics.RenderEffect.createChainEffect(android.graphics.RenderEffect.createBlurEffect(26f, 26f, android.graphics.Shader.TileMode.CLAMP), inner).asComposeRenderEffect()
}

@Composable
private fun Modifier.liquidGlass(shape: androidx.compose.ui.graphics.Shape, tint: Color = Color(0xFF0E1118), strength: Float = 1f): Modifier {
    val bd = LocalBackdrop.current
    val blurOn = bd != null && android.os.Build.VERSION.SDK_INT >= 31
    val mine = rememberGraphicsLayer()
    var pos by remember { mutableStateOf(Offset.Zero) }
    val fill = if (blurOn) 0.50f else 0.90f
    return this
        .clip(shape)
        .onGloballyPositioned { pos = it.positionInWindow() }
        .drawBehind {
            if (blurOn && bd != null) {
                if (android.os.Build.VERSION.SDK_INT >= 31) mine.renderEffect = glassEffect()
                mine.record { translate(bd.origin.x - pos.x, bd.origin.y - pos.y) { drawLayer(bd.layer) } }
                drawLayer(mine)
            }
        }
        .background(tint.copy(alpha = fill))
        .drawWithContent {
            drawContent()
            // kilau diagonal (sheen) seperti ::before pada .glass iOS
            drawRect(androidx.compose.ui.graphics.Brush.linearGradient(
                0f to Color.White.copy(alpha = 0.26f * strength), 0.4f to Color.Transparent, 0.7f to Color.Transparent, 1f to Color.White.copy(alpha = 0.10f * strength),
                start = Offset.Zero, end = Offset(size.width, size.height),
            ))
            // garis cahaya tipis di sisi dalam bagian atas (inset highlight)
            drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.55f * strength), Color.Transparent)), topLeft = Offset(size.width * 0.12f, 1.5f), size = androidx.compose.ui.geometry.Size(size.width * 0.76f, 1.2f))
        }
        .border(1.dp, androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color.White.copy(alpha = 0.62f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.30f))), shape)
}

/** Gradien tetap di tepi layar (tidak ikut bergeser bersama bilah, jadi tidak ada celah kosong saat efek pegas memantul). */
@Composable
private fun BoxScope.Scrim(visible: Boolean, top: Boolean, height: androidx.compose.ui.unit.Dp) {
    AnimatedVisibility(visible, Modifier.align(if (top) Alignment.TopCenter else Alignment.BottomCenter), enter = fadeIn(tween(220)), exit = fadeOut(tween(180))) {
        Box(Modifier.fillMaxWidth().height(height).background(if (top) ScrimTop else ScrimBottom))
    }
}

/** Animasi memuat tanpa teks: tiga titik yang berdenyut bergantian. */
@Composable
private fun LoadingDots(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "dots")
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0..2) {
            val a by t.animateFloat(0.25f, 1f, infiniteRepeatable(tween(520, delayMillis = i * 150), RepeatMode.Reverse), label = "d$i")
            Box(Modifier.size(9.dp).graphicsLayer { scaleX = 0.6f + 0.4f * a; scaleY = 0.6f + 0.4f * a; alpha = a }.clip(CircleShape).background(Nn.Red))
        }
    }
}

/** Kerangka halaman saat gambar dimuat: kilau bergerak, tanpa angka atau huruf. */
@Composable
private fun PageSkeleton(modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "sk")
    val x by t.animateFloat(-1f, 2f, infiniteRepeatable(tween(1300), RepeatMode.Restart), label = "x")
    Box(modifier.background(Color(0xFF0B1018)).drawBehind {
        val w = size.width
        drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color.Transparent, Color(0x1AFFFFFF), Color.Transparent), startX = x * w - w * 0.4f, endX = x * w + w * 0.4f))
    }, contentAlignment = Alignment.Center) { LoadingDots() }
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
    var chId by rememberSaveable { mutableStateOf(startCh) }
    var d by remember { mutableStateOf(KomikCache.detail(src, id)) }
    LaunchedEffect(src, id) {
        if (d == null) runCatching { KomikApi.detail(src, id).also { KomikCache.putDetail(src, id, it) } }.onSuccess { d = it }
    }
    val chapters = d?.chapters.orEmpty()
    val idx = chapters.indexOfFirst { it.id == chId }
    val cur = chapters.getOrNull(idx)
    val prev = if (idx >= 0) chapters.getOrNull(idx + 1) else null        // lebih lama
    val next = if (idx > 0) chapters.getOrNull(idx - 1) else null         // lebih baru

    var set by remember(chId) { mutableStateOf<KomikPageSet?>(null) }
    var err by remember(chId) { mutableStateOf<String?>(null) }
    var tick by remember(chId) { mutableIntStateOf(0) }
    LaunchedEffect(chId, tick) {
        set = null; err = null
        try { set = KomikReader.pages(src, chId, force = tick > 0) }
        catch (e: KomikError) { err = e.message } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { err = "Gagal memuat chapter." }
    }

    val list = remember(chId) { LazyListState() }
    var ui by remember { mutableStateOf(true) }
    val total = set?.images?.size ?: 0
    // pengaturan baca (tersimpan di HP)
    var mode by remember { mutableStateOf(prefs.getString("nk_read_mode", "scroll") ?: "scroll") }
    var rtl by remember { mutableStateOf(prefs.getString("nk_read_dir", "ltr") == "rtl") }
    var autoHide by remember { mutableStateOf(prefs.getBoolean("nk_read_autohide", true)) }
    var full by remember { mutableStateOf(prefs.getBoolean("nk_read_full", true)) }
    var autoScroll by remember { mutableIntStateOf(prefs.getInt("nk_read_as", 0)) }
    var autoNext by remember { mutableIntStateOf(prefs.getInt("nk_read_an", 0)) }
    var menu by remember { mutableStateOf(false) }
    var chSheet by remember { mutableStateOf(false) }
    // slide tidak tersedia untuk manhwa/manhua (strip panjang)
    val kindText = (d?.type.orEmpty() + " " + d?.tags.orEmpty().joinToString(" ")).lowercase()
    var stripSeen by remember(id) { mutableStateOf(false) }
    val longStrip = "manhwa" in kindText || "manhua" in kindText || stripSeen
    val onRatio = { rt: Float -> if (rt > 2.3f && !stripSeen) { stripSeen = true; if (mode == "slide") NnToast.show("Halaman panjang — dialihkan ke mode scroll.") } }
    val slide = mode == "slide" && !longStrip
    var slidePage by remember(chId) { mutableIntStateOf(1) }
    val listPage by remember(chId, total) { derivedStateOf { if (total == 0) 1 else (list.firstVisibleItemIndex + 1).coerceIn(1, total) } }
    val page = if (slide) slidePage else listPage
    var wasSlide by remember { mutableStateOf(slide) }
    LaunchedEffect(slide) { if (wasSlide && !slide && set != null) list.scrollToItem((slidePage - 1).coerceAtLeast(0)); wasSlide = slide }
    val label = cur?.ch.orEmpty().ifEmpty { chId }
    val autoHideNow by androidx.compose.runtime.rememberUpdatedState(autoHide)
    val uiNow by androidx.compose.runtime.rememberUpdatedState(ui)

    // layar penuh imersif (disembunyikan setelah transisi masuk selesai supaya halaman di belakang tidak melonjak)
    val act = ctx as? Activity
    LaunchedEffect(act, full, ui, menu, chSheet) {
        if (act == null) return@LaunchedEffect
        val ctl = WindowCompat.getInsetsController(act.window, act.window.decorView)
        ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        // bilah status & navigasi HP muncul/hilang bersama bilah pembaca (seperti Ninokuu PWA)
        if (full && !ui && !menu && !chSheet) ctl.hide(WindowInsetsCompat.Type.systemBars()) else ctl.show(WindowInsetsCompat.Type.systemBars())
    }
    DisposableEffect(act) {
        onDispose { act?.let { WindowCompat.getInsetsController(it.window, it.window.decorView).show(WindowInsetsCompat.Type.systemBars()) }; KomikReader.flush() }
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
    LaunchedEffect(chId) {
        KomikReadMarks.mark(src, id, chId)
        KomikReader.setLastChapterId(src, id, chId)
        ui = true
    }
    LaunchedEffect(set) {
        val s = set ?: return@LaunchedEffect
        val at = KomikReader.readPos(src, id, chId)
        if (at > 1 && at < s.images.size) list.scrollToItem(at - 1)
        // bilah tersembunyi sendiri setelah sebentar agar halaman langsung terlihat penuh
        if (!slide && autoHide) { delay(1800); ui = false }
    }
    // posisi halaman → HP seketika, ke akun (riwayat) berkala
    LaunchedEffect(set, d?.title, slide) {
        val s = set ?: return@LaunchedEffect
        val x = d
        snapshotFlow { if (slide) slidePage else listPage }.collect { p ->
            KomikReader.savePos(src, id, chId, p, s.images.size)
            if (x != null) KomikReader.noteRead(src, id, x.title, x.cover, label, p)
        }
    }
    // akhir chapter terlihat (gulir: item penutup; slide: halaman penutup)
    var endVisible by remember(chId) { mutableStateOf(false) }
    LaunchedEffect(set, slide) {
        val s = set ?: return@LaunchedEffect
        if (slide) return@LaunchedEffect
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index == s.images.size }.collect { endVisible = it }
    }
    // EXP baca: akhir chapter terlihat dan chapter sudah terbuka ≥ 15 detik
    LaunchedEffect(set) {
        set ?: return@LaunchedEffect
        val opened = System.currentTimeMillis()
        snapshotFlow { endVisible }.first { it }
        val left = 15_500L - (System.currentTimeMillis() - opened)
        if (left > 0) delay(left)
        KomikReader.award(src, id, label)
    }
    fun goChapter(c: String?) { if (c != null) { KomikReader.flush(); chId = c } }
    // lanjut otomatis ke chapter berikutnya setelah akhir chapter terlihat selama N detik
    var autoLeft by remember(chId) { mutableIntStateOf(0) }
    LaunchedEffect(chId, endVisible, autoNext, next?.id) {
        if (endVisible && autoNext > 0 && next != null) {
            for (n in autoNext downTo 1) { autoLeft = n; delay(1000) }
            autoLeft = 0; goChapter(next.id)
        } else autoLeft = 0
    }
    // gulir otomatis (mode gulir)
    LaunchedEffect(set, slide, autoScroll) {
        if (set == null || slide || autoScroll <= 0) return@LaunchedEffect
        val perSec = listOf(0f, 60f, 130f, 240f)[autoScroll.coerceIn(0, 3)] * ctx.resources.displayMetrics.density
        var last = androidx.compose.runtime.withFrameNanos { it }
        while (true) {
            val now = androidx.compose.runtime.withFrameNanos { it }
            val dist = perSec * (now - last) / 1_000_000_000f; last = now
            if (!list.isScrollInProgress || true) list.scrollBy(dist)
        }
    }
    // gulir ≈ 70 px → bilah hilang sendiri (bila "Sembunyikan menu otomatis" aktif)
    val hideOnScroll = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            var acc = 0f
            override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                if (source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput && autoHideNow && uiNow) {
                    acc += kotlin.math.abs(available.y)
                    if (acc > 70f) { acc = 0f; ui = false }
                } else if (!uiNow) acc = 0f
                return Offset.Zero
            }
        }
    }

    BackHandler { if (menu) menu = false else exit() }

    val backdropLayer = rememberGraphicsLayer()
    val backdrop = remember { Backdrop(backdropLayer) }
    CompositionLocalProvider(LocalBackdrop provides backdrop) {
    Box(Modifier.fillMaxSize().background(Color(0xFF05080D))) {
        val s = set
        when {
            err != null -> Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Chapter tidak bisa dibuka", color = Nn.Tx, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(err.orEmpty(), color = Nn.Mu, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, bottom = 18.dp))
                Text("Coba lagi", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Nn.Red).clickable { tick++ }.padding(horizontal = 24.dp, vertical = 12.dp))
            }
            s == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LoadingDots()
                    Text("Memuat halaman", color = Nn.Mu, fontSize = 13.sp, modifier = Modifier.padding(top = 16.dp))
                }
            }
            slide -> androidx.compose.runtime.key(chId) { SlideReader(
                s, src, d?.title.orEmpty(), backdrop, onRatio, label, startPage = if (listPage > 1) listPage else KomikReader.readPos(src, id, chId), rtl = rtl, ui = ui, onUi = { ui = it }, autoHide = autoHide,
                autoLeft = autoLeft, nextCh = next?.ch, onNext = { goChapter(next?.id) }, onBack = { exit() }, onSettings = { menu = !menu }, onPage = { slidePage = it }, onEnd = { endVisible = it },
            ) }
            else -> LazyColumn(
                Modifier.fillMaxSize().backdropSource(backdrop).nestedScroll(hideOnScroll).pointerInput(Unit) { detectTapGestures(onTap = { ui = !ui }) },
                state = list,
            ) {
                itemsIndexed(s.images, key = { i, _ -> "$chId#$i" }) { i, u -> PageImage(u, s.ref, src, i + 1, onRatio = onRatio) }
                item(key = "$chId#end") { EndOfChapter(label, next?.ch, autoLeft, onNext = { goChapter(next?.id) }, onBack = { exit() }) }
            }
        }

        // ---- bilah atas (gulir): gradien + pegas; diturunkan supaya tidak tertutup kamera depan / bilah status yang ditarik ----
        Scrim(ui && !slide, true, 190.dp)
        AnimatedVisibility(
            ui && !slide, Modifier.align(Alignment.TopCenter),
            enter = fadeIn(tween(200)) + slideInVertically(SpringIn) { -it / 2 }, exit = fadeOut(tween(160)) + slideOutVertically(SpringOut) { -it / 2 },
        ) {
            Box(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility).padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 26.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassRound("back", "Kembali") { exit() }
                    Row(
                        Modifier.weight(1f).liquidGlass(RoundedCornerShape(24.dp)).clickable { chSheet = true }.padding(horizontal = 16.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(d?.title.orEmpty(), color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Chapter $label", color = Nn.Mu, fontSize = 11.sp, maxLines = 1)
                        }
                        Icon(NnIcons.get("down", 2.2f), null, tint = Nn.Mu, modifier = Modifier.size(15.dp))
                    }
                    GlassRound("refresh", "Muat ulang chapter") { tick++ }
                    GlassRound("dots", "Pengaturan baca") { menu = !menu }
                }
            }
        }

        // ---- bilah bawah (gulir): gradien + pegas ----
        Scrim(ui && set != null && !slide, false, 230.dp)
        AnimatedVisibility(
            ui && set != null && !slide, Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(200)) + slideInVertically(SpringIn) { it / 2 }, exit = fadeOut(tween(160)) + slideOutVertically(SpringOut) { it / 2 },
        ) {
            Box(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility).padding(start = 12.dp, end = 12.dp, top = 26.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(22.dp)).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text("$page / $total", color = Nn.Tx, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        SeekTrack(page, total, { p -> sc.launch { list.scrollToItem((p - 1).coerceIn(0, (total - 1).coerceAtLeast(0))) } }, Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassRound("back", "Chapter sebelumnya", enabled = prev != null, size = 48) { goChapter(prev?.id) }
                        Row(
                            Modifier.weight(1f).height(48.dp).then(if (next != null) Modifier.clip(RoundedCornerShape(24.dp)).background(Nn.Red) else Modifier.liquidGlass(RoundedCornerShape(24.dp))).clickable(enabled = next != null) { goChapter(next?.id) },
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(NnIcons.get(if (next != null) "play" else "check", 2f), null, tint = if (next != null) Color.White else Nn.Mu, modifier = Modifier.size(16.dp))
                            Text(if (next != null) "  Lanjut ke Chapter ${next.ch}" else "  Chapter terakhir", color = if (next != null) Color.White else Nn.Mu, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        GlassRound(if (next != null) "chev" else "home", if (next != null) "Chapter berikutnya" else "Kembali ke info komik", size = 48) { if (next != null) goChapter(next.id) else exit() }
                    }
                }
            }
        }

        // ---- menu pengaturan (sama dengan menu "Mode baca" di Ninokuu PWA) ----
        if (menu) Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { menu = false })
        AnimatedVisibility(
            menu, Modifier.align(if (slide) Alignment.BottomEnd else Alignment.TopEnd),
            enter = fadeIn(tween(160)) + androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(0.8f, 420f), initialScale = 0.88f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, if (slide) 1f else 0f)),
            exit = fadeOut(tween(120)) + androidx.compose.animation.scaleOut(tween(140), targetScale = 0.92f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, if (slide) 1f else 0f)),
        ) {
            ReaderMenu(
                Modifier.then(if (slide) Modifier.windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility).padding(end = 12.dp, bottom = 96.dp) else Modifier.windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility).padding(end = 12.dp, top = 8.dp + 52.dp + 10.dp)),
                mode, rtl, longStrip, label, autoHide, full, autoScroll, autoNext,
                onMode = { m -> mode = m; prefs.edit().putString("nk_read_mode", m).apply() },
                onDir = { r -> rtl = r; prefs.edit().putString("nk_read_dir", if (r) "rtl" else "ltr").apply() },
                onChapters = { menu = false; chSheet = true },
                onAutoHide = { autoHide = it; prefs.edit().putBoolean("nk_read_autohide", it).apply() },
                onFull = { full = it; prefs.edit().putBoolean("nk_read_full", it).apply() },
                onAutoScroll = { autoScroll = it; prefs.edit().putInt("nk_read_as", it).apply() },
                onAutoNext = { autoNext = it; prefs.edit().putInt("nk_read_an", it).apply() },
            )
        }
        // saat menu terbuka bilah status HP ikut muncul: latarnya hitam transparan supaya ikon tetap terbaca
        androidx.compose.animation.AnimatedVisibility(menu || chSheet, Modifier.align(Alignment.TopCenter), enter = fadeIn(tween(160)), exit = fadeOut(tween(120))) {
            Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Color(0x99000000)))
        }
    }
    }
    if (chSheet) ChapterSheet(chapters, chId, onPick = { c -> chSheet = false; goChapter(c) }, onClose = { chSheet = false })
}

/** Menu "Mode baca" (gaya sama dengan Ninokuu PWA): mode, arah geser, daftar chapter, lalu pengaturan bacaan. */
@Composable
private fun ReaderMenu(
    modifier: Modifier, mode: String, rtl: Boolean, longStrip: Boolean, label: String, autoHide: Boolean, full: Boolean, autoScroll: Int, autoNext: Int,
    onMode: (String) -> Unit, onDir: (Boolean) -> Unit, onChapters: () -> Unit, onAutoHide: (Boolean) -> Unit, onFull: (Boolean) -> Unit, onAutoScroll: (Int) -> Unit, onAutoNext: (Int) -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.fillMaxWidth(0.8f).heightIn(max = 560.dp).liquidGlass(shape, Color(0xFF141A26), 1.2f).verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        MenuCap("MODE BACA")
        Segmented(listOf("scroll" to "Scroll", "slide" to "Slide"), if (longStrip) "scroll" else mode) { if (longStrip) NnToast.show("Slide tidak tersedia untuk manhwa/manhua.") else onMode(it) }
        if (longStrip) Text("Slide tak tersedia untuk manhwa/manhua.", color = Nn.Mu, fontSize = 12.sp)
        if (mode == "slide" && !longStrip) {
            Text("Arah geser", color = Nn.Mu, fontSize = 12.sp)
            Segmented(listOf("ltr" to "Ki → Ka", "rtl" to "Ka → Ki"), if (rtl) "rtl" else "ltr") { onDir(it == "rtl") }
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, Nn.Line, RoundedCornerShape(16.dp)).clickable(onClick = onChapters).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            Icon(NnIcons.get("list", 2f), null, tint = Nn.Gold, modifier = Modifier.size(18.dp))
            Text("  Chapter ", color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(label, color = Nn.Mu, fontSize = 14.sp)
        }
        MenuCap("BACAAN")
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0x14FFFFFF)).padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Sembunyikan menu otomatis", color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                androidx.compose.material3.Switch(
                    autoHide, onAutoHide,
                    colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = Nn.Red, checkedThumbColor = Color.White, uncheckedTrackColor = Nn.S2, uncheckedThumbColor = Nn.Mu, uncheckedBorderColor = Nn.Line),
                )
            }
            Text("Gulir otomatis", color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Segmented(listOf("0" to "OFF", "1" to "1×", "2" to "2×", "3" to "3×"), autoScroll.toString()) { onAutoScroll(it.toInt()) }
            Text("Layar", color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Segmented(listOf("std" to "Standar", "full" to "Fullscreen"), if (full) "full" else "std") { onFull(it == "full") }
            Text("Lanjut otomatis", color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Segmented(listOf("0" to "OFF", "1" to "1 dtk", "2" to "2 dtk", "3" to "3 dtk", "5" to "5 dtk"), autoNext.toString()) { onAutoNext(it.toInt()) }
        }
    }
}

@Composable
private fun MenuCap(t: String) { Text(t, color = Nn.Mu, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, modifier = Modifier.padding(start = 2.dp)) }

/** Daftar chapter (ketuk untuk pindah), chapter yang sedang dibaca ditandai. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChapterSheet(chapters: List<com.ninonime.app.data.komik.KomikChapter>, curId: String, onPick: (String) -> Unit, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val shown = remember(chapters, q) { if (q.isBlank()) chapters else chapters.filter { it.ch.contains(q.trim(), true) || it.title.contains(q.trim(), true) } }
    ModalBottomSheet(onDismissRequest = onClose, containerColor = Color(0xFF121826), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
            Text("Daftar chapter", color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            androidx.compose.foundation.text.BasicTextField(
                q, { q = it }, singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(color = Nn.Tx, fontSize = 14.sp), cursorBrush = androidx.compose.ui.graphics.SolidColor(Nn.Red),
                modifier = Modifier.padding(vertical = 12.dp).fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
                decorationBox = { inner -> Box { if (q.isEmpty()) Text("Cari nomor atau judul chapter…", color = Nn.Mu, fontSize = 14.sp); inner() } },
            )
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                items(shown.size, key = { shown[it].id }) { i ->
                    val c = shown[i]; val on = c.id == curId
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) Color(0x22E0242B) else Color.Transparent).clickable { onPick(c.id) }.padding(horizontal = 12.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(buildString { append(if (c.ch.isNotEmpty()) "Chapter ${c.ch}" else "Chapter"); if (c.title.isNotEmpty()) append(" · ").append(c.title) }, color = if (on) Nn.RedT else Nn.Tx, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassRound(icon: String, desc: String, enabled: Boolean = true, size: Int = 44, onClick: () -> Unit) {
    Box(
        Modifier.size(size.dp).liquidGlass(CircleShape)
            .clickable(remember { MutableInteractionSource() }, null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(NnIcons.get(icon, 2.2f), desc, tint = if (enabled) Nn.Tx else Nn.Mu.copy(alpha = 0.4f), modifier = Modifier.size(20.dp)) }
}

/** Satu halaman: lebar penuh, tinggi mengikuti gambar; tempat kosong + putaran selama memuat, ketuk untuk mengulang bila gagal. */
@Composable
private fun PageImage(url: String, ref: String, src: String, n: Int, fit: Boolean = false, onRatio: (Float) -> Unit = {}) {
    val ctx = LocalContext.current
    var attempt by remember(url) { mutableIntStateOf(0) }
    androidx.compose.runtime.key(attempt) {
        val req = ImageRequest.Builder(ctx).data(KomikImg.direct(url)).apply {
            val r = KomikImg.parts(url).second.ifEmpty { ref }
            if (r.isNotEmpty()) addHeader("Referer", r)
        }.crossfade(true).build()
        SubcomposeAsyncImage(
            req, contentDescription = "Halaman $n", modifier = if (fit) Modifier.fillMaxSize() else Modifier.fillMaxWidth(), contentScale = if (fit) ContentScale.Fit else ContentScale.FillWidth,
            onSuccess = { st -> val dr = st.result.drawable; if (dr.intrinsicWidth > 0) onRatio(dr.intrinsicHeight.toFloat() / dr.intrinsicWidth) },
            loading = { PageSkeleton(if (fit) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(460.dp)) },
            error = {
                Column(
                    (if (fit) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(300.dp)).background(Color(0xFF0B1018)).clickable { attempt++ },
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Halaman $n gagal dimuat", color = Nn.Mu, fontSize = 13.sp)
                    Text("Ketuk untuk mengulang", color = Nn.RedT, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                }
            },
        )
    }
}

@Composable
private fun EndOfChapter(label: String, nextCh: String?, autoLeft: Int, onNext: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 56.dp).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Akhir chapter $label", color = Nn.Mu, fontSize = 13.sp)
        if (autoLeft > 0) Text("Lanjut otomatis dalam $autoLeft dtk", color = Nn.Mu, fontSize = 12.sp)
        if (nextCh != null) Row(
            Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(25.dp)).background(Nn.Red).clickable(onClick = onNext),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            Icon(NnIcons.get("play", 2f), null, tint = Color.White, modifier = Modifier.size(16.dp))
            Text("  Lanjut ke Chapter $nextCh", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
        } else Text("Kamu sudah sampai di chapter terakhir", color = Nn.Soft, fontSize = 13.sp)
        Text("Kembali ke info komik", color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(14.dp)).border(1.dp, Nn.Line, RoundedCornerShape(14.dp)).clickable(onClick = onBack).padding(horizontal = 20.dp, vertical = 11.dp))
    }
}

/** Jalur posisi halaman: ketuk atau seret untuk loncat. */
@Composable
private fun SeekTrack(page: Int, total: Int, onSeek: (Int) -> Unit, modifier: Modifier = Modifier) {
    var w by remember { mutableIntStateOf(1) }
    val frac = if (total > 1) (page - 1f) / (total - 1) else 1f
    fun at(x: Float): Int = if (total <= 1) 1 else (((x / w.coerceAtLeast(1)).coerceIn(0f, 1f)) * (total - 1)).roundToInt() + 1
    Canvas(
        modifier.height(44.dp).onSizeChanged { w = it.width }
            .pointerInput(total) { detectTapGestures { o -> onSeek(at(o.x)) } }
            .pointerInput(total) { detectHorizontalDragGestures { c, _ -> onSeek(at(c.position.x)) } },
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
    s: KomikPageSet, src: String, title: String, backdrop: Backdrop, onRatio: (Float) -> Unit, label: String, startPage: Int, rtl: Boolean, ui: Boolean, onUi: (Boolean) -> Unit, autoHide: Boolean, autoLeft: Int,
    nextCh: String?, onNext: () -> Unit, onBack: () -> Unit, onSettings: () -> Unit, onPage: (Int) -> Unit, onEnd: (Boolean) -> Unit,
) {
    val sc = rememberCoroutineScope()
    val total = s.images.size
    val pager = rememberPagerState(initialPage = (startPage - 1).coerceIn(0, total)) { total + 1 }
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { onPage((it + 1).coerceAtMost(total)); onEnd(it >= total) } }
    val autoHideNow by androidx.compose.runtime.rememberUpdatedState(autoHide)
    LaunchedEffect(pager) { snapshotFlow { pager.isScrollInProgress }.collect { if (it && autoHideNow) onUi(false) } }
    fun go(i: Int) { sc.launch { pager.animateScrollToPage(i.coerceIn(0, total)) } }
    val cur = pager.currentPage
    val shownPage = (cur + 1).coerceAtMost(total)
    // sisi kiri/kanan layar: arah mengikuti "arah geser" (Ka → Ki membalik)
    val leftStep = if (rtl) 1 else -1
    Box(
        Modifier.fillMaxSize().background(Color(0xFF0B0B0B)).pointerInput(rtl, total) {
            detectTapGestures { o ->
                val f = o.x / size.width.coerceAtLeast(1)
                when { f < 0.3f -> go(pager.currentPage + leftStep); f > 0.7f -> go(pager.currentPage - leftStep); else -> onUi(!ui) }
            }
        },
    ) {
        HorizontalPager(pager, Modifier.fillMaxSize().backdropSource(backdrop), reverseLayout = rtl, beyondViewportPageCount = 1, key = { "p$it" }) { i ->
            if (i < total) PageImage(s.images[i], s.ref, src, i + 1, fit = true, onRatio = onRatio)
            else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { EndOfChapter(label, nextCh, autoLeft, onNext = onNext, onBack = onBack) }
        }
        // atas: tombol kembali + judul & chapter, diturunkan supaya tidak tertutup kamera depan / bilah status yang ditarik
        Scrim(ui, true, 190.dp)
        AnimatedVisibility(
            ui, Modifier.align(Alignment.TopCenter),
            enter = fadeIn(tween(200)) + slideInVertically(SpringIn) { -it / 2 }, exit = fadeOut(tween(160)) + slideOutVertically(SpringOut) { -it / 2 },
        ) {
            Box(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility).padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 26.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassRound("back", "Kembali ke info komik") { onBack() }
                    Column(Modifier.weight(1f).liquidGlass(RoundedCornerShape(24.dp)).padding(horizontal = 16.dp, vertical = 7.dp)) {
                        Text(title, color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Chapter $label", color = Nn.Mu, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
        Scrim(ui, false, 190.dp)
        AnimatedVisibility(
            ui, Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(200)) + slideInVertically(SpringIn) { it / 2 }, exit = fadeOut(tween(160)) + slideOutVertically(SpringOut) { it / 2 },
        ) {
            Box(Modifier.fillMaxWidth()) {
                SlideBar(shownPage, total, onBack, onSettings, onFirst = { go(if (rtl) total else 0) }, onLeft = { go(cur + leftStep) }, onRight = { go(cur - leftStep) }, onLast = { go(if (rtl) 0 else total) })
            }
        }
    }
}

@Composable
private fun SlideBar(page: Int, total: Int, onBack: () -> Unit, onSettings: () -> Unit, onFirst: () -> Unit, onLeft: () -> Unit, onRight: () -> Unit, onLast: () -> Unit) {
    val tint = Color(0xFFD9D9D9)
    val shape = RoundedCornerShape(26.dp)
    Row(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility).padding(start = 12.dp, end = 12.dp, top = 30.dp, bottom = 26.dp)
            .liquidGlass(shape).height(52.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clickable(remember { MutableInteractionSource() }, null, onClick = onBack), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("back", 2.2f), "Kembali", tint = tint, modifier = Modifier.size(20.dp))
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            BarGlyph("«", onFirst); BarGlyph("‹", onLeft)
            Text(
                buildAnnotatedString { withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = Color.White)) { append("$page") }; append(" of "); withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = Color.White)) { append("$total") } },
                color = tint, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 10.dp), maxLines = 1,
            )
            BarGlyph("›", onRight); BarGlyph("»", onLast)
        }
        Box(Modifier.size(44.dp).clickable(remember { MutableInteractionSource() }, null, onClick = onSettings), contentAlignment = Alignment.Center) {
            Icon(KomikIcons.get("sliders"), "Pengaturan baca", tint = tint, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun BarGlyph(g: String, onClick: () -> Unit) {
    Box(Modifier.size(width = 42.dp, height = 44.dp).clickable(remember { MutableInteractionSource() }, null, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(g, color = Color(0xFFD9D9D9), fontSize = 24.sp, fontWeight = FontWeight.Bold)
    }
}
