package com.ninonime.app.ui.komik

import android.graphics.Bitmap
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
import com.ninonime.app.ui.screens.shareImage
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

private fun pageRequest(ctx: android.content.Context, url: String, ref: String, hardware: Boolean): ImageRequest =
    ImageRequest.Builder(ctx).data(KomikImg.direct(url)).apply {
        val r = KomikImg.parts(url).second.ifEmpty { ref }
        if (r.isNotEmpty()) addHeader("Referer", r)
    }.allowHardware(hardware).build()

private suspend fun loadPage(ctx: android.content.Context, url: String, ref: String): Bitmap? {
    val res = coil.Coil.imageLoader(ctx).execute(pageRequest(ctx, url, ref, hardware = false))
    val dr = (res as? SuccessResult)?.drawable ?: return null
    return (dr as? BitmapDrawable)?.bitmap ?: runCatching { dr.toBitmap() }.getOrNull()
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
    var stage by remember { mutableStateOf("sheet") }          // sheet | pick | busy
    val caption = "$title — Chapter $chapter — dibaca di Ninokuu"

    fun shareWhole() {
        stage = "busy"
        sc.launch {
            val bmp = loadPage(ctx, pages[p - 1], ref)
            if (bmp == null) { NnToast.show("Halaman belum bisa dimuat. Coba lagi."); onClose(); return@launch }
            runCatching { shareImage(ctx, bmp, caption, "halaman-$p.png", "Bagikan halaman") }.onFailure { NnToast.show("Tidak bisa membagikan gambar.") }
            onClose()
        }
    }

    when (stage) {
        "sheet" -> ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color(0xFF1B1E25), scrimColor = Color(0x9E03050A)) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Halaman $p dari $total", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("$title — Chapter $chapter", color = Color(0xFFB5B9C4), fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF0B0B0B)), contentAlignment = Alignment.Center) {
                    AsyncImage(pageRequest(ctx, pages[p - 1], ref, true), "Halaman $p", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                }
                ShareRow("Pilih bagian lalu bagikan", "Mulai dari halaman di layar, bisa melewati batas halaman") { stage = "pick" }
                ShareRow("Bagikan seluruh halaman", null) { shareWhole() }
            }
        }
        "pick" -> SharePicker(pages, ref, p, onCancel = onClose, onWhole = { shareWhole() }) { bmp ->
            stage = "busy"
            sc.launch {
                runCatching { shareImage(ctx, bmp, caption, "halaman-$p.png", "Bagikan halaman") }.onFailure { NnToast.show("Tidak bisa membagikan gambar.") }
                onClose()
            }
        }
        else -> Dialog(onDismissRequest = {}, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.size(260.dp, 130.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF1B1E25)), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                LoadingDots()
                Text("Menyiapkan gambar…", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
                Text("Lembar bagikan akan muncul sebentar lagi", color = Color(0xFFB5B9C4), fontSize = 11.5.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun ShareRow(text: String, sub: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF2A2E37)).clickable(remember { MutableInteractionSource() }, null, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(NnIcons.get("send", 2f), null, tint = Color(0xFFFF5A5F), modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(text, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
            if (sub != null) Text(sub, color = Color(0xFF9EA3AF), fontSize = 11.5.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** Layar pemilih bagian: tumpukan halaman (atas, di layar, bawah) + kotak pilihan yang bisa digeser dan ditarik tepinya. */
@Composable
private fun SharePicker(pages: List<String>, ref: String, page: Int, onCancel: () -> Unit, onWhole: () -> Unit, onShare: (Bitmap) -> Unit) {
    val ctx = LocalContext.current
    val sc = rememberCoroutineScope()
    val win = remember(page, pages.size) { ShareMath.pageWindow(page, pages.size) }
    var bmps by remember { mutableStateOf<List<Bitmap>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var spans by remember { mutableStateOf<List<Pair<Int, Int>>>(emptyList()) }      // rentang y tiap halaman di tumpukan (piksel penuh)
    var stackW by remember { mutableStateOf(1) }
    var stackH by remember { mutableStateOf(1) }
    var rect by remember { mutableStateOf(Rect.Zero) }                               // dalam piksel layar pratinjau
    var made by remember { mutableStateOf(false) }
    var dispW by remember { mutableStateOf(1f) }                                     // ukuran pratinjau di layar (piksel)
    var dispH by remember { mutableStateOf(1f) }

    LaunchedEffect(win) {
        val loaded = win.map { n -> loadPage(ctx, pages[n - 1], ref) }
        if (loaded.any { it == null }) { failed = true; return@LaunchedEffect }
        withContext(Dispatchers.Default) {
            val src = loaded.filterNotNull()
            val w = ShareMath.stackWidth(src.map { it.width }, src.map { it.height })
            val hs = ShareMath.scaledHeights(src.map { it.width }, src.map { it.height }, w)
            val scaled = src.mapIndexed { i, b -> if (b.width == w && b.height == hs[i]) b else Bitmap.createScaledBitmap(b, w, hs[i], true) }
            val sp = ShareMath.spans(hs); val h = hs.sum()
            // pratinjau diperkecil supaya aman digambar di GPU
            val ps = minOf(1f, 2400f / h, 900f / w)
            val pw = (w * ps).toInt().coerceAtLeast(1); val ph = (h * ps).toInt().coerceAtLeast(1)
            val pv = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
            val cv = android.graphics.Canvas(pv); cv.drawColor(android.graphics.Color.WHITE)
            val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
            scaled.forEachIndexed { i, b -> cv.drawBitmap(b, null, android.graphics.RectF(0f, sp[i].first * ps, pw.toFloat(), sp[i].second * ps), paint) }
            bmps = scaled; spans = sp; stackW = w; stackH = h; preview = pv
        }
    }

    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF05080D)).statusBarsPadding().navigationBarsPadding()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("Pilih bagian · Halaman ${win.first}–${win.last}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("Seret garis untuk mengatur, seret kotak untuk memindahkan", color = Color(0xFF9EA3AF), fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                val pv = preview
                if (failed) Text("Halaman belum bisa dimuat.", color = Color(0xFFB5B9C4), fontSize = 13.sp)
                else if (pv == null) LoadingDots()
                else {
                    val d = LocalDensity.current
                    val maxWpx = with(d) { maxWidth.toPx() }; val maxHpx = with(d) { maxHeight.toPx() }
                    val k = minOf(maxWpx / pv.width, maxHpx / pv.height)
                    val dw = pv.width * k; val dh = pv.height * k
                    // kotak awal = halaman yang sedang di layar (bagian tengah tumpukan)
                    LaunchedEffect(pv, dw, dh) {
                        dispW = dw; dispH = dh
                        if (!made) {
                            val i = (page - win.first).coerceIn(0, spans.lastIndex)
                            rect = Rect(0f, spans[i].first.toFloat() / stackH * dh, dw, spans[i].second.toFloat() / stackH * dh); made = true
                        }
                    }
                    val slop = with(d) { 30.dp.toPx() }; val minSide = with(d) { 48.dp.toPx() }
                    Box(
                        Modifier.size(with(d) { dw.toDp() }, with(d) { dh.toDp() })
                            .pointerInput(dw, dh) {
                                awaitEachGesture {
                                    val down = awaitFirstDown()
                                    val r0 = rect; val pt = down.position
                                    val inY = pt.y > r0.top - slop && pt.y < r0.bottom + slop
                                    val inX = pt.x > r0.left - slop && pt.x < r0.right + slop
                                    val eL = inY && abs(pt.x - r0.left) < slop; val eR = inY && abs(pt.x - r0.right) < slop
                                    val eT = inX && abs(pt.y - r0.top) < slop; val eB = inX && abs(pt.y - r0.bottom) < slop
                                    val move = !(eL || eR || eT || eB) && r0.contains(pt)
                                    if (!(eL || eR || eT || eB || move)) return@awaitEachGesture
                                    do {
                                        val ev = awaitPointerEvent()
                                        val c = ev.changes.first()
                                        val dx = c.positionChange().x; val dy = c.positionChange().y
                                        var l = rect.left; var t = rect.top; var r = rect.right; var b = rect.bottom
                                        if (move) {
                                            val w0 = r - l; val h0 = b - t
                                            l = (l + dx).coerceIn(0f, dw - w0); t = (t + dy).coerceIn(0f, dh - h0); r = l + w0; b = t + h0
                                        } else {
                                            if (eL) l += dx; if (eR) r += dx; if (eT) t += dy; if (eB) b += dy
                                            val (nl, nr) = ShareMath.clampSpan(l, r, dw, minSide); val (nt, nb) = ShareMath.clampSpan(t, b, dh, minSide)
                                            l = nl; r = nr; t = nt; b = nb
                                        }
                                        rect = Rect(l, t, r, b)
                                        c.consume()
                                    } while (ev.changes.any { it.pressed })
                                }
                            },
                    ) {
                        Image(pv.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                        Canvas(Modifier.fillMaxSize()) {
                            val dim = Color(0xAA000000); val r = rect
                            drawRect(dim, Offset.Zero, Size(size.width, r.top))
                            drawRect(dim, Offset(0f, r.bottom), Size(size.width, size.height - r.bottom))
                            drawRect(dim, Offset(0f, r.top), Size(r.left, r.height))
                            drawRect(dim, Offset(r.right, r.top), Size(size.width - r.right, r.height))
                            drawRect(Color.White, r.topLeft, r.size, style = Stroke(2.dp.toPx()))
                            val hr = 5.dp.toPx(); val cs = listOf(r.topLeft, r.topRight, r.bottomLeft, r.bottomRight, Offset(r.center.x, r.top), Offset(r.center.x, r.bottom), Offset(r.left, r.center.y), Offset(r.right, r.center.y))
                            cs.forEach { drawCircle(Color(0xFFE0242B), hr, it); drawCircle(Color.White, hr, it, style = Stroke(1.5.dp.toPx())) }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PickBtn("Batal", false, Modifier.weight(1f), onCancel)
                PickBtn("Seluruh", false, Modifier.weight(1f)) { if (preview != null) rect = Rect(0f, 0f, dispW, dispH) }
                PickBtn("Bagikan", true, Modifier.weight(1f)) {
                    val src = bmps
                    if (src == null || preview == null || rect.width <= 0f) return@PickBtn
                    val r = rect; val fx = stackW / dispW; val fy = stackH / dispH
                    sc.launch { onShare(withContext(Dispatchers.Default) { cropStack(src, spans, r, fx, fy) }) }
                }
            }
        }
    }
}

@Composable
private fun PickBtn(text: String, primary: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.height(46.dp).clip(shape).then(if (primary) Modifier.background(Nn.Red) else Modifier.background(Color(0xFF1B1E25)).border(1.dp, Color(0x33FFFFFF), shape)).clickable(remember { MutableInteractionSource() }, null, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (primary) Icon(NnIcons.get("send", 2f), null, tint = Color.White, modifier = Modifier.size(17.dp).padding(end = 0.dp))
        Text((if (primary) "  " else "") + text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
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
