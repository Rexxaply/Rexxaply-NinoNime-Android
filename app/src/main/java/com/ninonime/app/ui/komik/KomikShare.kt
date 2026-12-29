package com.ninonime.app.ui.komik

import android.graphics.Bitmap
import kotlinx.coroutines.flow.first
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.activity.compose.BackHandler
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.ninonime.app.data.komik.KomikImg
import com.ninonime.app.data.komik.ShareMath
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

private fun pageRequest(ctx: android.content.Context, url: String, ref: String, hardware: Boolean): ImageRequest =
    ImageRequest.Builder(ctx).data(KomikImg.direct(url)).apply {
        val r = KomikImg.parts(url).second.ifEmpty { ref }
        if (KomikImg.prefersNoRef(url)) addHeader(KomikImg.NO_REF_HEADER, "1") else if (r.isNotEmpty()) addHeader("Referer", r)
    }.allowHardware(hardware).build()

private suspend fun loadPage(ctx: android.content.Context, url: String, ref: String): Bitmap? {
    val res = coil.Coil.imageLoader(ctx).execute(pageRequest(ctx, url, ref, hardware = false))
    val dr = (res as? SuccessResult)?.drawable ?: return null
    return (dr as? BitmapDrawable)?.bitmap ?: runCatching { dr.toBitmap() }.getOrNull()
}

private fun saveShareUri(ctx: android.content.Context, bmp: Bitmap, fileName: String): android.net.Uri {
    val dir = java.io.File(ctx.cacheDir, "share").apply { mkdirs() }
    val out = java.io.File(dir, fileName)
    out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", out)
}

/** Bagikan teks chapter (judul, nomor, dan tautannya) lewat Android Share Sheet. */
internal fun shareChapterText(ctx: android.content.Context, text: String) {
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, text) }
    runCatching { ctx.startActivity(android.content.Intent.createChooser(send, "Bagikan chapter").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { NnToast.show("Tidak bisa membagikan chapter.") }
}

private fun launchShareChooser(ctx: android.content.Context, uri: android.net.Uri, text: String, title: String) {
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(android.content.Intent.EXTRA_STREAM, uri)
        putExtra(android.content.Intent.EXTRA_TEXT, text)
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(android.content.Intent.createChooser(send, title).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
}

/**
 * Alur "Share": lembar pilihan (bagikan seluruh halaman / pilih bagian) → pemilih bagian di tumpukan 3 halaman
 * (satu di atas, halaman di layar, satu di bawah) yang kotaknya bisa digeser & diubah ukurannya → gambar dibuat lalu dibagikan.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KomikShareFlow(pages: List<String>, ref: String, page: Int, title: String, chapter: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val sc = rememberCoroutineScope()
    val total = pages.size
    val p = page.coerceIn(1, total.coerceAtLeast(1))
    var stage by remember { mutableStateOf("sheet") }          // sheet | pick
    var isSharing by remember { mutableStateOf(false) }
    val caption = "$title, Chapter $chapter. Dibaca di Ninokuu"

    fun startShare(produce: suspend () -> Bitmap?) {
        if (isSharing) return
        isSharing = true
        sc.launch {
            try {
                val uri = coroutineScope {
                    val uriJob = async(Dispatchers.IO) {
                        val bmp = produce() ?: return@async null
                        saveShareUri(ctx, bmp, "halaman-$p.png")
                    }
                    delay(1000L)
                    uriJob.await()
                }
                if (uri == null) {
                    NnToast.show("Halaman belum bisa dimuat. Coba lagi.")
                } else {
                    runCatching { launchShareChooser(ctx, uri, caption, "Bagikan halaman") }
                        .onFailure { NnToast.show("Tidak bisa membagikan gambar.") }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                NnToast.show("Tidak bisa membagikan gambar.")
            } finally {
                isSharing = false
                onClose()
            }
        }
    }

    when (stage) {
        "sheet" -> ModalBottomSheet(
            onDismissRequest = { if (!isSharing) onClose() },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF1B1E25),
            scrimColor = Color(0x9E03050A),
        ) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Halaman $p dari $total", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("$title, Chapter $chapter", color = Color(0xFFB5B9C4), fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF0B0B0B)), contentAlignment = Alignment.Center) {
                    AsyncImage(pageRequest(ctx, pages[p - 1], ref, true), "Halaman $p", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                }
                ShareRow("Pilih bagian lalu bagikan", "Mulai dari halaman di layar, bisa melewati batas halaman", enabled = !isSharing, loading = false) { stage = "pick" }
                ShareRow("Bagikan seluruh halaman", null, enabled = !isSharing, loading = isSharing) {
                    startShare { loadPage(ctx, pages[p - 1], ref) }
                }
            }
        }
        else -> SharePicker(
            pages, ref, p, isSharing = isSharing,
            onCancel = { if (!isSharing) onClose() },
            onShare = { produce -> startShare(produce) },
        )
    }
}

@Composable
private fun ShareRow(text: String, sub: String?, enabled: Boolean = true, loading: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (enabled || loading) Color(0xFF2A2E37) else Color(0xFF23262E))
            .clickable(remember { MutableInteractionSource() }, null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(18.dp), color = Color(0xFFFF5A5F), strokeWidth = 2.dp)
        else Icon(NnIcons.get("send", 2f), null, tint = if (enabled) Color(0xFFFF5A5F) else Color(0x66FF5A5F), modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(if (loading) "Menyiapkan..." else text, color = if (enabled || loading) Color.White else Color(0x88FFFFFF), fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
            if (sub != null && !loading) Text(sub, color = Color(0xFF9EA3AF), fontSize = 11.5.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/**
 * Layar pemilih bagian (seperti Ninokuu PWA): tumpukan halaman (atas, di layar, bawah) selebar layar dan bisa digulir;
 * kotak pilihan diatur dengan menarik garis tepinya (menarik garis ke ujung layar ikut menggulir). Geser di tempat lain = gulir.
 * Tampil sebagai lapisan penuh di atas pembaca (bukan Dialog) supaya tombol bawah selalu pas di layar.
 */
@Composable
private fun SharePicker(pages: List<String>, ref: String, page: Int, isSharing: Boolean, onCancel: () -> Unit, onShare: (suspend () -> Bitmap?) -> Unit) {
    val ctx = LocalContext.current
    val win = remember(page, pages.size) { ShareMath.pageWindow(page, pages.size) }
    var bmps by remember { mutableStateOf<List<Bitmap>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var tiles by remember { mutableStateOf<List<Bitmap>?>(null) }                     // pratinjau dipotong per 2048 px (aman untuk GPU)
    var pvW by remember { mutableStateOf(1) }
    var pvH by remember { mutableStateOf(1) }
    var spans by remember { mutableStateOf<List<Pair<Int, Int>>>(emptyList()) }      // rentang y tiap halaman di tumpukan (piksel penuh)
    var stackW by remember { mutableStateOf(1) }
    var stackH by remember { mutableStateOf(1) }
    var rect by remember { mutableStateOf(Rect.Zero) }                               // dalam piksel konten pratinjau
    var made by remember { mutableStateOf(false) }
    var dispW by remember { mutableStateOf(1f) }
    var dispH by remember { mutableStateOf(1f) }
    val scroll = rememberScrollState()

    BackHandler(enabled = !isSharing, onBack = onCancel)
    LaunchedEffect(win) {
        val loaded = win.map { n -> loadPage(ctx, pages[n - 1], ref) }
        if (loaded.any { it == null }) { failed = true; return@LaunchedEffect }
        val screenW = ctx.resources.displayMetrics.widthPixels.toFloat()
        withContext(Dispatchers.Default) {
            val src = loaded.filterNotNull()
            val w = ShareMath.stackWidth(src.map { it.width }, src.map { it.height })
            val hs = ShareMath.scaledHeights(src.map { it.width }, src.map { it.height }, w)
            val scaled = src.mapIndexed { i, b -> if (b.width == w && b.height == hs[i]) b else Bitmap.createScaledBitmap(b, w, hs[i], true) }
            val sp = ShareMath.spans(hs); val h = hs.sum()
            // pratinjau setajam lebar layar; tinggi total dibatasi supaya memori aman
            val ps = minOf(1f, screenW / w, 9000f / h)
            val pw = (w * ps).toInt().coerceAtLeast(1); val ph = (h * ps).toInt().coerceAtLeast(1)
            val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
            val out = ArrayList<Bitmap>()
            var y0 = 0
            while (y0 < ph) {
                val th = minOf(2048, ph - y0)
                val tb = Bitmap.createBitmap(pw, th, Bitmap.Config.ARGB_8888)
                val cv = android.graphics.Canvas(tb); cv.drawColor(android.graphics.Color.WHITE)
                cv.translate(0f, -y0.toFloat())
                scaled.forEachIndexed { i, b ->
                    val a = sp[i].first * ps; val z = sp[i].second * ps
                    if (z > y0 && a < y0 + th) cv.drawBitmap(b, null, android.graphics.RectF(0f, a, pw.toFloat(), z), paint)
                }
                out += tb; y0 += th
            }
            bmps = scaled; spans = sp; stackW = w; stackH = h; pvW = pw; pvH = ph; tiles = out
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color(0xFF05080D))
            // tahan semua sentuhan supaya pembaca di bawahnya tidak ikut bereaksi
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false); do { val e = awaitPointerEvent() } while (e.changes.any { it.pressed }) } },
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("Pilih bagian · Halaman ${win.first}–${win.last}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("Tarik tepi untuk ukuran, tahan kotak untuk geser", color = Color(0xFF9EA3AF), fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                val ts = tiles
                if (failed) Text("Halaman belum bisa dimuat.", color = Color(0xFFB5B9C4), fontSize = 13.sp, modifier = Modifier.align(Alignment.Center))
                else if (ts == null) Box(Modifier.align(Alignment.Center)) { LoadingDots() }
                else {
                    val d = LocalDensity.current
                    val pad = with(d) { 14.dp.toPx() }
                    val viewH = with(d) { maxHeight.toPx() }
                    val dw = with(d) { maxWidth.toPx() } - pad * 2
                    val k = dw / pvW; val dh = pvH * k
                    // kotak awal = halaman yang sedang di layar; gulir supaya tepi atasnya terlihat
                    LaunchedEffect(ts, dw) {
                        dispW = dw; dispH = dh
                        if (!made) {
                            val i = (page - win.first).coerceIn(0, spans.lastIndex)
                            rect = Rect(0f, spans[i].first.toFloat() / stackH * dh, dw, spans[i].second.toFloat() / stackH * dh); made = true
                            snapshotFlow { scroll.maxValue }.first { it != Int.MAX_VALUE }
                            scroll.scrollTo((rect.top - with(d) { 24.dp.toPx() }).toInt().coerceAtLeast(0))
                        }
                    }
                    val slop = with(d) { 26.dp.toPx() }; val minSide = with(d) { 48.dp.toPx() }
                    val edgeZone = with(d) { 64.dp.toPx() }; val step = with(d) { 9.dp.toPx() }
                    val padTopPx = with(d) { 8.dp.toPx() }
                    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                    var isMovingBox by remember { mutableStateOf(false) }
                    val rectNow by androidx.compose.runtime.rememberUpdatedState(rect)
                    val onRectNow by androidx.compose.runtime.rememberUpdatedState<(Rect) -> Unit> { rect = it }
                    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(with(d) { dw.toDp() }, with(d) { dh.toDp() })
                                .pointerInput(dw, dh, viewH) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val r0 = rectNow; val pt = down.position
                                        val inY = pt.y > r0.top - slop && pt.y < r0.bottom + slop
                                        val inX = pt.x > r0.left - slop && pt.x < r0.right + slop
                                        val eL = inY && abs(pt.x - r0.left) < slop; val eR = !eL && inY && abs(pt.x - r0.right) < slop
                                        val eT = inX && abs(pt.y - r0.top) < slop; val eB = !eT && inX && abs(pt.y - r0.bottom) < slop
                                        if (eL || eR || eT || eB) {
                                            down.consume()
                                            val gx = if (eL) pt.x - r0.left else if (eR) pt.x - r0.right else 0f
                                            val gy = if (eT) pt.y - r0.top else if (eB) pt.y - r0.bottom else 0f
                                            var pos = pt
                                            while (true) {
                                                val ev = withTimeoutOrNull(16L) { awaitPointerEvent() }
                                                if (ev != null) {
                                                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                    if (!c.pressed) break
                                                    pos = c.position; c.consume()
                                                }
                                                // garis atas/bawah didorong ke ujung layar → gulir otomatis, garis ikut jari
                                                if (eT || eB) {
                                                    val vy = pos.y + padTopPx - scroll.value
                                                    val want = when { vy > viewH - edgeZone -> step; vy < edgeZone -> -step; else -> 0f }
                                                    if (want != 0f) { val used = scroll.dispatchRawDelta(want); pos = Offset(pos.x, pos.y + used) }
                                                }
                                                val cur = rectNow
                                                var l = cur.left; var t = cur.top; var r = cur.right; var b = cur.bottom
                                                if (eL) l = pos.x - gx; if (eR) r = pos.x - gx; if (eT) t = pos.y - gy; if (eB) b = pos.y - gy
                                                val (nl, nr) = ShareMath.clampSpan(l, r, dw, minSide); val (nt, nb) = ShareMath.clampSpan(t, b, dh, minSide)
                                                onRectNow(Rect(nl, nt, nr, nb))
                                            }
                                            return@awaitEachGesture
                                        }
                                        // tahan di dalam kotak (di luar pegangan tepi) → pindahkan posisi kotak; geser langsung = gulir biasa
                                        val insideBox = pt.x > r0.left && pt.x < r0.right && pt.y > r0.top && pt.y < r0.bottom
                                        if (!insideBox) return@awaitEachGesture
                                        val touchSlop = viewConfiguration.touchSlop
                                        var lastPos = pt
                                        var held = false
                                        try {
                                            withTimeout(280L) {
                                                while (true) {
                                                    val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Main)
                                                    if (ev.changes.count { it.pressed } != 1) break
                                                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                    if (!c.pressed || c.isConsumed) break
                                                    if ((c.position - pt).getDistance() > touchSlop) break
                                                    lastPos = c.position
                                                    val fin = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Final)
                                                    if (fin.changes.any { it.isConsumed }) break
                                                }
                                            }
                                        } catch (e: androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException) {
                                            held = true
                                        }
                                        if (!held) return@awaitEachGesture
                                        isMovingBox = true
                                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                        try {
                                            while (true) {
                                                val ev = withTimeoutOrNull(16L) { awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Main) }
                                                var dy = 0f
                                                if (ev != null) {
                                                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                    if (!c.pressed) break
                                                    dy = c.position.y - lastPos.y
                                                    lastPos = c.position
                                                    c.consume()
                                                }
                                                val vy = lastPos.y + padTopPx - scroll.value
                                                val want = when { vy > viewH - edgeZone -> step; vy < edgeZone -> -step; else -> 0f }
                                                if (want != 0f) {
                                                    val used = scroll.dispatchRawDelta(want)
                                                    if (used != 0f) {
                                                        lastPos = Offset(lastPos.x, lastPos.y + used)
                                                        dy += used
                                                    }
                                                }
                                                if (dy != 0f) {
                                                    val cur = rectNow
                                                    val (nt, nb) = ShareMath.moveSpan(cur.top, cur.bottom, dy, dh)
                                                    onRectNow(Rect(cur.left, nt, cur.right, nb))
                                                }
                                            }
                                        } finally {
                                            isMovingBox = false
                                        }
                                    }
                                },
                        ) {
                            Column(Modifier.fillMaxSize()) {
                                ts.forEach { tb -> Image(tb.asImageBitmap(), null, Modifier.fillMaxWidth().height(with(d) { (tb.height * k).toDp() }), contentScale = ContentScale.FillBounds) }
                            }
                            Canvas(Modifier.fillMaxSize()) {
                                val dim = Color(0xB3000000); val r = rect
                                drawRect(dim, Offset.Zero, Size(size.width, r.top))
                                drawRect(dim, Offset(0f, r.bottom), Size(size.width, size.height - r.bottom))
                                drawRect(dim, Offset(0f, r.top), Size(r.left, r.height))
                                drawRect(dim, Offset(r.right, r.top), Size(size.width - r.right, r.height))
                                if (isMovingBox) {
                                    drawRect(Color(0x22FFFFFF), r.topLeft, r.size)
                                    drawRect(Color(0x55FFFFFF), r.topLeft, r.size, style = Stroke(8.dp.toPx()))
                                }
                                drawRect(Color.White, r.topLeft, r.size, style = Stroke((if (isMovingBox) 3.dp else 2.dp).toPx()))
                                // pegangan putih bulat seperti Ninokuu PWA
                                val lw = 40.dp.toPx(); val th = 6.dp.toPx(); val cr = CornerRadius(th / 2)
                                drawRoundRect(Color.White, Offset(r.center.x - lw / 2, r.top - th / 2), Size(lw, th), cr)
                                drawRoundRect(Color.White, Offset(r.center.x - lw / 2, r.bottom - th / 2), Size(lw, th), cr)
                                drawRoundRect(Color.White, Offset(r.left - th / 2, r.center.y - lw / 2), Size(th, lw), cr)
                                drawRoundRect(Color.White, Offset(r.right - th / 2, r.center.y - lw / 2), Size(th, lw), cr)
                            }
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x1FFFFFFF)))
            Row(Modifier.fillMaxWidth().background(Color(0xFF0B0E14)).padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PickBtn("Batal", false, Modifier.weight(1f), enabled = !isSharing, loading = false, onClick = onCancel)
                PickBtn("Seluruh", false, Modifier.weight(1f), enabled = !isSharing && tiles != null, loading = false) { if (tiles != null) rect = Rect(0f, 0f, dispW, dispH) }
                PickBtn("Bagikan", true, Modifier.weight(1f), enabled = !isSharing && tiles != null && bmps != null && rect.width > 0f, loading = isSharing) {
                    val src = bmps
                    if (src == null || tiles == null || rect.width <= 0f) return@PickBtn
                    val r = rect; val fx = stackW / dispW; val fy = stackH / dispH
                    onShare { cropStack(src, spans, r, fx, fy) }
                }
            }
        }
    }
}

@Composable
private fun PickBtn(text: String, primary: Boolean, modifier: Modifier, enabled: Boolean = true, loading: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val bg = when {
        primary -> if (enabled || loading) Nn.Red else Nn.Red.copy(alpha = 0.55f)
        else -> if (enabled) Color(0xFF1B1E25) else Color(0xFF15181E)
    }
    val fg = if (enabled || loading) Color.White else Color(0x77FFFFFF)
    Row(
        modifier.height(46.dp).clip(shape)
            .then(if (primary) Modifier.background(bg) else Modifier.background(bg).border(1.dp, if (enabled) Color(0x33FFFFFF) else Color(0x1AFFFFFF), shape))
            .clickable(remember { MutableInteractionSource() }, null, enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
            Text("  Menyiapkan...", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        } else {
            if (primary) Icon(NnIcons.get("send", 2f), null, tint = fg, modifier = Modifier.size(17.dp))
            Text((if (primary) "  " else "") + text, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
    }
}

/** Potong tumpukan halaman (piksel penuh) sesuai kotak pilihan; kotak boleh melintasi batas halaman. */
private fun cropStack(src: List<Bitmap>, spans: List<Pair<Int, Int>>, r: Rect, fx: Float, fy: Float): Bitmap {
    val stackW = src.first().width; val stackH = spans.last().second
    val l = (r.left * fx).toInt().coerceIn(0, stackW - 1); val rr = (r.right * fx).toInt().coerceIn(l + 1, stackW)
    val t = (r.top * fy).toInt().coerceIn(0, stackH - 1); val bb = (r.bottom * fy).toInt().coerceIn(t + 1, stackH)
    val out = Bitmap.createBitmap(rr - l, bb - t, Bitmap.Config.ARGB_8888)
    val cv = android.graphics.Canvas(out); cv.drawColor(android.graphics.Color.WHITE)
    val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
    src.forEachIndexed { i, b ->
        val (s0, e0) = spans[i]
        val a0 = maxOf(t, s0); val a1 = minOf(bb, e0)
        if (a1 > a0) cv.drawBitmap(b, android.graphics.Rect(l, a0 - s0, rr, a1 - s0), android.graphics.Rect(0, a0 - t, rr - l, a1 - t), paint)
    }
    return out
}
