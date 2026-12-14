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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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

/**
 * Pembaca chapter (tahap 1, mode gulir): layar penuh imersif, bilah atas/bawah muncul-hilang dengan ketukan,
 * seek halaman, chapter sebelumnya/berikutnya, posisi halaman diingat, riwayat & EXP baca ke akun (sama dengan Ninokuu web).
 */
@Composable
fun KomikReaderScreen(src: String, id: String, startCh: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val sc = rememberCoroutineScope()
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
    // mode baca: gulir (webtoon) atau slide (halaman demi halaman); slide tidak tersedia untuk manhwa/manhua (strip panjang)
    val prefs = com.ninonime.app.data.Supa.prefs()
    var mode by remember { mutableStateOf(prefs.getString("nk_read_mode", "scroll") ?: "scroll") }
    var rtl by remember { mutableStateOf(prefs.getString("nk_read_dir", "ltr") == "rtl") }
    var settings by remember { mutableStateOf(false) }
    val kindText = (d?.type.orEmpty() + " " + d?.tags.orEmpty().joinToString(" ")).lowercase()
    val longStrip = "manhwa" in kindText || "manhua" in kindText
    val slide = mode == "slide" && !longStrip
    var slidePage by remember(chId) { mutableIntStateOf(1) }
    val listPage by remember(chId, total) { derivedStateOf { if (total == 0) 1 else (list.firstVisibleItemIndex + 1).coerceIn(1, total) } }
    val page = if (slide) slidePage else listPage
    var wasSlide by remember { mutableStateOf(slide) }
    LaunchedEffect(slide) { if (wasSlide && !slide && set != null) list.scrollToItem((slidePage - 1).coerceAtLeast(0)); wasSlide = slide }
    val label = cur?.ch.orEmpty().ifEmpty { chId }

    // layar penuh imersif selama membaca
    val act = ctx as? Activity
    DisposableEffect(act) {
        if (act == null) return@DisposableEffect onDispose { }
        val ctl = WindowCompat.getInsetsController(act.window, act.window.decorView)
        ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ctl.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { ctl.show(WindowInsetsCompat.Type.systemBars()); KomikReader.flush() }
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
        if (!slide) { delay(1800); ui = false }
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
    // EXP baca: akhir chapter terlihat dan chapter sudah terbuka ≥ 15 detik
    LaunchedEffect(set) {
        val s = set ?: return@LaunchedEffect
        val opened = System.currentTimeMillis()
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index == s.images.size }.first { it }
        val left = 15_500L - (System.currentTimeMillis() - opened)
        if (left > 0) delay(left)
        KomikReader.award(src, id, label)
    }

    fun goChapter(c: String?) { if (c != null) { KomikReader.flush(); chId = c } }
    BackHandler { onBack() }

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
                    CircularProgressIndicator(color = Nn.Red, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
                    Text(if (label.isNotEmpty()) "Menyiapkan Chapter $label…" else "Menyiapkan halaman…", color = Nn.Mu, fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp))
                }
            }
            slide -> androidx.compose.runtime.key(chId) { SlideReader(
                s, src, label, startPage = if (listPage > 1) listPage else KomikReader.readPos(src, id, chId), rtl = rtl, ui = ui, onUi = { ui = it },
                nextCh = next?.ch, onNext = { goChapter(next?.id) }, onBack = onBack, onSettings = { settings = true }, onPage = { slidePage = it },
            ) }
            else -> LazyColumn(
                Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onTap = { ui = !ui }) },
                state = list,
            ) {
                itemsIndexed(s.images, key = { i, _ -> "$chId#$i" }) { i, u -> PageImage(u, s.ref, src, i + 1) }
                item(key = "$chId#end") { EndOfChapter(label, next?.ch, onNext = { goChapter(next?.id) }, onBack = onBack) }
            }
        }

        // ---- bilah atas ----
        AnimatedVisibility(ui && !slide, Modifier.align(Alignment.TopCenter), enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { -it / 2 }, exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { -it / 2 }) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassRound("back", "Kembali") { onBack() }
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(Glass).border(1.dp, Nn.Line, RoundedCornerShape(24.dp)).padding(horizontal = 16.dp, vertical = 7.dp),
                ) {
                    Text(d?.title.orEmpty(), color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Chapter $label", color = Nn.Mu, fontSize = 11.sp, maxLines = 1)
                }
                GlassRound("refresh", "Muat ulang chapter") { tick++ }
                GlassRound("dots", "Pengaturan baca") { settings = true }
            }
        }

        // ---- bilah bawah ----
        AnimatedVisibility(ui && set != null && !slide, Modifier.align(Alignment.BottomCenter), enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 }, exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { it / 2 }) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Glass).border(1.dp, Nn.Line, RoundedCornerShape(22.dp)).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text("$page / $total", color = Nn.Tx, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    SeekTrack(page, total, { p -> sc.launch { list.scrollToItem((p - 1).coerceIn(0, (total - 1).coerceAtLeast(0))) } }, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassRound("back", "Chapter sebelumnya", enabled = prev != null, size = 48) { goChapter(prev?.id) }
                    Row(
                        Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(24.dp)).background(if (next != null) Nn.Red else Glass)
                            .clickable(enabled = next != null) { goChapter(next?.id) },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(NnIcons.get(if (next != null) "play" else "check", 2f), null, tint = if (next != null) Color.White else Nn.Mu, modifier = Modifier.size(16.dp))
                        Text(if (next != null) "  Lanjut ke Chapter ${next.ch}" else "  Chapter terakhir", color = if (next != null) Color.White else Nn.Mu, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    GlassRound(if (next != null) "chev" else "home", if (next != null) "Chapter berikutnya" else "Kembali ke info komik", size = 48) { if (next != null) goChapter(next.id) else onBack() }
                }
            }
        }
    }
    if (settings) ReaderSettings(
        mode, rtl, longStrip,
        onMode = { m -> mode = m; prefs.edit().putString("nk_read_mode", m).apply() },
        onDir = { r -> rtl = r; prefs.edit().putString("nk_read_dir", if (r) "rtl" else "ltr").apply() },
        onClose = { settings = false },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderSettings(mode: String, rtl: Boolean, longStrip: Boolean, onMode: (String) -> Unit, onDir: (Boolean) -> Unit, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, containerColor = Color(0xFF121826), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Mode baca", color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Segmented(listOf("scroll" to "Scroll", "slide" to "Slide"), if (longStrip) "scroll" else mode) { if (longStrip) NnToast.show("Slide tidak tersedia untuk manhwa/manhua.") else onMode(it) }
            if (longStrip) Text("Slide tidak tersedia untuk manhwa/manhua.", color = Nn.Mu, fontSize = 12.sp)
            if (mode == "slide" && !longStrip) {
                Text("Arah geser", color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                Segmented(listOf("ltr" to "Ki → Ka", "rtl" to "Ka → Ki"), if (rtl) "rtl" else "ltr") { onDir(it == "rtl") }
                Text("Ketuk sisi kiri layar untuk halaman sebelumnya dan sisi kanan untuk berikutnya (dibalik pada Ka → Ki).", color = Nn.Mu, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun GlassRound(icon: String, desc: String, enabled: Boolean = true, size: Int = 44, onClick: () -> Unit) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(Glass).border(1.dp, Nn.Line, CircleShape)
            .clickable(remember { MutableInteractionSource() }, null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(NnIcons.get(icon, 2.2f), desc, tint = if (enabled) Nn.Tx else Nn.Mu.copy(alpha = 0.4f), modifier = Modifier.size(20.dp)) }
}

/** Satu halaman: lebar penuh, tinggi mengikuti gambar; tempat kosong + putaran selama memuat, ketuk untuk mengulang bila gagal. */
@Composable
private fun PageImage(url: String, ref: String, src: String, n: Int, fit: Boolean = false) {
    val ctx = LocalContext.current
    var attempt by remember(url) { mutableIntStateOf(0) }
    androidx.compose.runtime.key(attempt) {
        val req = ImageRequest.Builder(ctx).data(KomikImg.direct(url)).apply {
            val r = KomikImg.parts(url).second.ifEmpty { ref }
            if (r.isNotEmpty()) addHeader("Referer", r)
        }.crossfade(true).build()
        SubcomposeAsyncImage(
            req, contentDescription = "Halaman $n", modifier = if (fit) Modifier.fillMaxSize() else Modifier.fillMaxWidth(), contentScale = if (fit) ContentScale.Fit else ContentScale.FillWidth,
            loading = { Box((if (fit) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(460.dp)).background(Color(0xFF0B1018)), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Nn.Mu, strokeWidth = 2.dp, modifier = Modifier.size(24.dp)) } },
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
private fun EndOfChapter(label: String, nextCh: String?, onNext: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 56.dp).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Akhir chapter $label", color = Nn.Mu, fontSize = 13.sp)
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
 * Mode slide: halaman demi halaman memenuhi layar di antara dua bilah gelap (atas & bawah) berisi
 * ⟵ kembali · « ‹ "n of total" › » · pengaturan. Ketuk sisi kiri = halaman sebelumnya, sisi kanan = berikutnya, tengah = tampil/sembunyikan bilah.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SlideReader(
    s: KomikPageSet, src: String, label: String, startPage: Int, rtl: Boolean, ui: Boolean, onUi: (Boolean) -> Unit,
    nextCh: String?, onNext: () -> Unit, onBack: () -> Unit, onSettings: () -> Unit, onPage: (Int) -> Unit,
) {
    val sc = rememberCoroutineScope()
    val total = s.images.size
    val pager = rememberPagerState(initialPage = (startPage - 1).coerceIn(0, total)) { total + 1 }
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { onPage((it + 1).coerceAtMost(total)) } }
    fun go(i: Int) { sc.launch { pager.animateScrollToPage(i.coerceIn(0, total)) } }
    val cur = pager.currentPage
    val shownPage = (cur + 1).coerceAtMost(total)
    // sisi kiri/kanan layar: arah mengikuti "arah geser" (Ka → Ki membalik)
    val leftStep = if (rtl) 1 else -1
    Column(Modifier.fillMaxSize().background(Color(0xFF0B0B0B))) {
        AnimatedVisibility(ui, enter = fadeIn(tween(160)), exit = fadeOut(tween(140))) { SlideBar(shownPage, total, rtl, onBack, onSettings, onFirst = { go(if (rtl) total else 0) }, onLeft = { go(cur + leftStep) }, onRight = { go(cur - leftStep) }, onLast = { go(if (rtl) 0 else total) }, top = true) }
        Box(
            Modifier.weight(1f).fillMaxWidth().pointerInput(rtl, total) {
                detectTapGestures { o ->
                    val f = o.x / size.width.coerceAtLeast(1)
                    when { f < 0.3f -> go(pager.currentPage + leftStep); f > 0.7f -> go(pager.currentPage - leftStep); else -> onUi(!ui) }
                }
            },
        ) {
            HorizontalPager(pager, Modifier.fillMaxSize(), reverseLayout = rtl, beyondViewportPageCount = 1, key = { "p$it" }) { i ->
                if (i < total) PageImage(s.images[i], s.ref, src, i + 1, fit = true)
                else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { EndOfChapter(label, nextCh, onNext = onNext, onBack = onBack) }
            }
        }
        AnimatedVisibility(ui, enter = fadeIn(tween(160)), exit = fadeOut(tween(140))) { SlideBar(shownPage, total, rtl, onBack, onSettings, onFirst = { go(if (rtl) total else 0) }, onLeft = { go(cur + leftStep) }, onRight = { go(cur - leftStep) }, onLast = { go(if (rtl) 0 else total) }, top = false) }
    }
}

@Composable
private fun SlideBar(
    page: Int, total: Int, rtl: Boolean, onBack: () -> Unit, onSettings: () -> Unit,
    onFirst: () -> Unit, onLeft: () -> Unit, onRight: () -> Unit, onLast: () -> Unit, top: Boolean,
) {
    val tint = Color(0xFFD9D9D9)
    Row(
        Modifier.fillMaxWidth().background(Color(0xFF171717)).then(if (top) Modifier.statusBarsPadding() else Modifier.navigationBarsPadding()).height(50.dp).padding(horizontal = 6.dp),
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
