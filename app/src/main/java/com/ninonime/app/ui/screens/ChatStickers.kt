package com.ninonime.app.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.Sticker
import com.ninonime.app.data.Stickers
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

private val SHEET = Color(0xFF121826)
private val SCRIM = Color(0x9E03050A)

/**
 * Panel stiker: tab Semua / Favorit / Buatanku (+ kotak "Buat" di Buatanku). Ketuk = kirim, tekan lama = lembar opsi.
 * [only] = (id pengguna, nama) → hanya stiker buatan orang itu ("Lihat stiker dari …").
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun StickerPanel(onPick: (Sticker) -> Unit, onClose: () -> Unit, only: Pair<String, String>? = null) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var items by remember { mutableStateOf<List<Sticker>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var more by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var creating by remember { mutableStateOf(false) }
    var opt by remember { mutableStateOf<String?>(null) }

    suspend fun page(before: Long?): List<Sticker> = when {
        only != null -> Stickers.byUser(only.first, before)
        tab == 0 -> Stickers.recent(before)
        tab == 1 -> Stickers.favs()
        else -> Stickers.byUser(null, before)
    }

    LaunchedEffect(tab, reload) {
        err = null
        try { val l = page(null); items = l; more = tab != 1 && l.size >= 60 }
        catch (e: Exception) { err = e.message ?: "Stiker belum bisa dimuat." }
    }

    ModalBottomSheet(
        onDismissRequest = onClose, containerColor = SHEET, scrimColor = SCRIM, dragHandle = null,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    ) {
        Column(Modifier.fillMaxWidth().height(480.dp).navigationBarsPadding().padding(horizontal = 14.dp).padding(top = 16.dp)) {
            if (only != null) Text(
                "Stiker dari ${only.second}", fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 4.dp, bottom = 12.dp),
            ) else Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Semua", "Favorit", "Buatanku").forEachIndexed { i, label ->
                    val on = tab == i
                    Text(
                        label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else Nn.Mu,
                        modifier = Modifier.clip(CircleShape).background(if (on) Nn.Red else Nn.S1).border(1.dp, if (on) Nn.Red else Nn.Line, CircleShape)
                            .clickable { if (tab != i) { tab = i; items = null } }.padding(horizontal = 15.dp, vertical = 7.dp),
                    )
                }
            }
            val l = items
            val mineTab = only == null && tab == 2
            when {
                err != null -> Text(
                    err.orEmpty() + "\nKetuk untuk coba lagi.", color = Nn.RedT, fontSize = 12.5.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(28.dp).clickable { reload++ },
                )
                l == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp))
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(4), modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (mineTab) item(key = "new") {
                        Column(
                            Modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Nn.Gold.copy(alpha = 0.08f))
                                .border(1.dp, Nn.Gold.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).clickable { creating = true },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(NnIcons.get("plus", 2.2f), null, tint = Nn.Gold, modifier = Modifier.size(24.dp))
                            Text("Buat", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, modifier = Modifier.padding(top = 3.dp))
                        }
                    }
                    items(l, key = { it.key }) { s ->
                        Box(
                            Modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Nn.S1)
                                .combinedClickable(onClick = { onPick(s) }, onLongClick = { opt = s.key }).padding(6.dp),
                        ) { AsyncImage(s.url, "Stiker", Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                    }
                    if (l.isEmpty() && !mineTab) item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            when {
                                only != null -> "Pengguna ini belum membuat stiker."
                                tab == 1 -> "Belum ada favorit. Ketuk stiker di chat, lalu pilih Tambah ke Favorit."
                                else -> "Belum ada stiker. Jadilah yang pertama membuat di tab Buatanku."
                            },
                            fontSize = 12.5.sp, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 30.dp, horizontal = 12.dp),
                        )
                    }
                    if (more) item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().padding(6.dp), contentAlignment = Alignment.Center) {
                            if (loadingMore) CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                            else Text(
                                "Muat lagi", color = Nn.Gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(CircleShape).clickable {
                                    loadingMore = true
                                    scope.launch {
                                        runCatching { page(l.lastOrNull()?.id) }.onSuccess { next ->
                                            items = l + next.filter { n -> l.none { it.key == n.key } }
                                            more = next.size >= 60
                                        }
                                        loadingMore = false
                                    }
                                }.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }
                    if (mineTab) item(key = "hint", span = { GridItemSpan(maxLineSpan) }) {
                        Text("Tekan lama stiker untuk favorit atau hapus.", fontSize = 11.sp, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                    }
                }
            }
        }
    }
    if (creating) StickerEditor(onDone = { creating = false; reload++ }, onClose = { creating = false })
    opt?.let { key ->
        StickerOptions(key, onSend = { s -> opt = null; onPick(s) }, onViewUser = null, onClose = { changed -> opt = null; if (changed) reload++ })
    }
}

/**
 * Lembar opsi saat stiker diketuk (seperti WhatsApp/Telegram): gambar besar, WATERMARK (hanya di sini, tidak menempel di
 * gambar), pembuat; Tambah/Hapus Favorit, Kirim stiker ini, Lihat stiker dari pembuat, Hapus stiker (milik sendiri).
 * [onClose] menerima true bila favorit/stiker berubah (panel memuat ulang).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StickerOptions(key: String, onSend: (Sticker) -> Unit, onViewUser: ((String, String) -> Unit)?, onClose: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember(key) { mutableStateOf<Sticker?>(null) }
    var loaded by remember(key) { mutableStateOf(false) }
    var changed by remember(key) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(key) {
        info = runCatching { Stickers.info(key) }.getOrNull()
        loaded = true
    }
    ModalBottomSheet(
        onDismissRequest = { onClose(changed) }, containerColor = SHEET, scrimColor = SCRIM, dragHandle = null,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(top = 20.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StickerImage(key, 168)
            val i = info
            if (i != null) {
                Text(i.wm, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
                Text("Dibuat oleh ${if (i.mine) "kamu" else i.owner}", fontSize = 11.5.sp, color = Nn.Mu, modifier = Modifier.padding(top = 2.dp))
            }
            Spacer(Modifier.height(16.dp))
            when {
                !loaded -> CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                i == null -> Text("Stiker ini sudah dihapus pembuatnya.", fontSize = 12.5.sp, color = Nn.Mu, modifier = Modifier.padding(bottom = 8.dp))
                else -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OptRow(if (i.fav) "heartF" else "heart", if (i.fav) "Hapus dari Favorit" else "Tambah ke Favorit", if (i.fav) Nn.RedT else Nn.Tx) {
                        if (busy) return@OptRow
                        busy = true
                        scope.launch {
                            val e = runCatching { Stickers.setFav(key, !i.fav) }.getOrElse { it.message ?: "Gagal, coba lagi." }
                            if (e != null) Toast.makeText(ctx, e, Toast.LENGTH_SHORT).show()
                            else { info = i.copy(fav = !i.fav); changed = true }
                            busy = false
                        }
                    }
                    OptRow("send", "Kirim stiker ini", Nn.Tx) { onSend(i) }
                    if (onViewUser != null && !i.mine && i.uid.isNotEmpty()) OptRow("user", "Lihat stiker dari ${i.owner}", Nn.Tx) { onViewUser(i.uid, i.owner) }
                    if (i.mine) OptRow("trash", "Hapus stiker", Nn.RedT) {
                        if (busy) return@OptRow
                        busy = true
                        scope.launch {
                            runCatching { Stickers.delete(key) }
                                .onSuccess { Toast.makeText(ctx, "Stiker dihapus", Toast.LENGTH_SHORT).show(); onClose(true) }
                                .onFailure { Toast.makeText(ctx, it.message ?: "Gagal menghapus.", Toast.LENGTH_SHORT).show() }
                            busy = false
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OptRow(icon: String, label: String, tint: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(NnIcons.get(icon, 2f), null, tint = tint, modifier = Modifier.size(19.dp))
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Buat stiker: pilih gambar → atur posisi (geser) & besar (cubit) dalam bingkai persegi → Kotak/Bulat → watermark (opsional)
// → WebP 512×512 maks ±140 KB → diunggah ke R2 lewat Worker.
// ---------------------------------------------------------------------------------------------------------------------

@Composable
internal fun StickerEditor(onDone: (Sticker) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    var round by remember { mutableStateOf(false) }
    var wm by remember { mutableStateOf("") }
    var zoom by remember { mutableFloatStateOf(1f) }
    var tx by remember { mutableFloatStateOf(0f) }
    var ty by remember { mutableFloatStateOf(0f) }
    var box by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val b = withContext(Dispatchers.IO) { loadBitmap(ctx, uri) }
            if (b == null) Toast.makeText(ctx, "Gambar tidak bisa dibuka.", Toast.LENGTH_SHORT).show()
            else { bmp = b; zoom = 1f; tx = 0f; ty = 0f }
        }
    }
    LaunchedEffect(Unit) { pick.launch("image/*") }

    /** Jaga supaya gambar selalu menutupi bingkai (tidak ada sisi kosong). */
    fun clamp() {
        val b = bmp ?: return
        if (box <= 0) return
        val s = max(box.toFloat() / b.width, box.toFloat() / b.height) * zoom
        val mx = ((b.width * s - box) / 2f).coerceAtLeast(0f)
        val my = ((b.height * s - box) / 2f).coerceAtLeast(0f)
        tx = tx.coerceIn(-mx, mx); ty = ty.coerceIn(-my, my)
    }

    Dialog(onDismissRequest = { if (!busy) onClose() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(
            Modifier.fillMaxSize().background(Nn.Bg).statusBarsPadding().navigationBarsPadding().imePadding()
                .verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Buat Stiker", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Box(Modifier.size(40.dp).clip(CircleShape).clickable(enabled = !busy, onClick = onClose), contentAlignment = Alignment.Center) {
                    Icon(NnIcons.get("x", 2.2f), "Tutup", tint = Nn.Mu, modifier = Modifier.size(18.dp))
                }
            }
            val b = bmp
            if (b == null) Column(
                Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(22.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(22.dp))
                    .clickable { pick.launch("image/*") },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Icon(NnIcons.get("image", 2f), null, tint = Nn.Gold, modifier = Modifier.size(32.dp))
                Text("Pilih gambar dari galeri", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            } else {
                // area gelap di luar bentuk Bulat = bagian yang nanti transparan
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(22.dp)).background(Nn.S2),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.fillMaxSize().clip(if (round) CircleShape else RoundedCornerShape(percent = 9))
                            .onSizeChanged { box = it.width; clamp() }
                            .pointerInput(b) {
                                detectTransformGestures { _, pan, z, _ ->
                                    zoom = (zoom * z).coerceIn(1f, 5f)
                                    tx += pan.x; ty += pan.y
                                    clamp()
                                }
                            },
                    ) {
                        Image(
                            b.asImageBitmap(), null, contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = tx; translationY = ty },
                        )
                    }
                }
                Text("Geser untuk mengatur posisi, cubit untuk memperbesar.", fontSize = 11.5.sp, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Kotak" to false, "Bulat" to true).forEach { (label, r) ->
                        val on = round == r
                        Text(
                            label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else Nn.Mu,
                            modifier = Modifier.clip(CircleShape).background(if (on) Nn.Red else Nn.S1).border(1.dp, if (on) Nn.Red else Nn.Line, CircleShape)
                                .clickable { round = r }.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            NnField(
                "Watermark (opsional)", wm, { if (it.length <= 40) wm = it }, placeholder = "Kosong = Ninokuu • username",
                hint = "Muncul saat stikernya diketuk, tidak menempel di gambar.",
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val shape = RoundedCornerShape(16.dp)
                Text(
                    if (b == null) "Pilih gambar" else "Ganti gambar", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable(enabled = !busy) { pick.launch("image/*") }.padding(vertical = 14.dp),
                )
                val can = b != null && !busy && box > 0
                Text(
                    if (busy) "Menyimpan…" else "Simpan stiker", fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    color = if (can) Color.White else Nn.Mu,
                    modifier = Modifier.weight(1f).clip(shape).background(if (can) Nn.Red else Nn.S2).clickable(enabled = can) {
                        val src = b ?: return@clickable
                        busy = true
                        val z = zoom; val x = tx; val y = ty; val bx = box; val r = round
                        scope.launch {
                            try {
                                val bytes = withContext(Dispatchers.Default) { encodeSticker(src, bx, z, x, y, r) }
                                    ?: throw ApiError("Gambar ini terlalu rumit untuk dijadikan stiker, coba gambar lain.")
                                val s = Stickers.create(bytes, wm)
                                Toast.makeText(ctx, "Stiker tersimpan", Toast.LENGTH_SHORT).show()
                                onDone(s)
                            } catch (e: Exception) {
                                Toast.makeText(ctx, e.message ?: "Gagal membuat stiker.", Toast.LENGTH_LONG).show()
                            }
                            busy = false
                        }
                    }.padding(vertical = 14.dp),
                )
            }
        }
    }
}

/** Buka gambar pilihan sebagai bitmap biasa (bukan HARDWARE, supaya bisa digambar ulang), sisi terpanjang maks 1600 px. */
private fun loadBitmap(ctx: Context, uri: Uri): Bitmap? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val m = max(info.size.width, info.size.height)
            if (m > 1600) {
                val f = 1600f / m
                d.setTargetSize((info.size.width * f).toInt().coerceAtLeast(1), (info.size.height * f).toInt().coerceAtLeast(1))
            }
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var ss = 1
        while (max(bounds.outWidth, bounds.outHeight) / ss > 1600) ss *= 2
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = ss }) }
    }
}.getOrNull()

/**
 * Gambar ulang isi bingkai persis seperti di layar ([boxPx] = sisi bingkai di layar, [zoom]/[tx]/[ty] = cubit & geser)
 * ke kanvas [size]×[size], lalu potong Kotak (sudut membulat) atau Bulat; di luar bentuk = transparan.
 */
private fun drawSticker(src: Bitmap, boxPx: Int, zoom: Float, tx: Float, ty: Float, round: Boolean, size: Int): Bitmap {
    val k = size / boxPx.toFloat()
    val s = max(boxPx.toFloat() / src.width, boxPx.toFloat() / src.height) * zoom * k
    val m = Matrix().apply {
        postTranslate(-src.width / 2f, -src.height / 2f)
        postScale(s, s)
        postTranslate(size / 2f + tx * k, size / 2f + ty * k)
    }
    val shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(m) }
    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
    val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    if (round) c.drawCircle(size / 2f, size / 2f, size / 2f, p)
    else { val r = size * 0.09f; c.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), r, r, p) }
    return out
}

private fun webp(b: Bitmap, quality: Int): ByteArray {
    val o = ByteArrayOutputStream()
    val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else legacyWebp()
    b.compress(format, quality, o)
    return o.toByteArray()
}

// Android 8–10 hanya punya CompressFormat.WEBP (usang sejak Android 11, tapi satu-satunya pilihan di versi itu)
@Suppress("DEPRECATION")
private fun legacyWebp() = Bitmap.CompressFormat.WEBP

/** WebP ≤ 140 KB (batas Worker 150 KB): turunkan kualitas dulu, lalu ukuran (512 → 384 → 320). null bila tetap terlalu besar. */
private fun encodeSticker(src: Bitmap, boxPx: Int, zoom: Float, tx: Float, ty: Float, round: Boolean): ByteArray? {
    if (boxPx <= 0) return null
    for (size in intArrayOf(512, 384, 320)) {
        val b = drawSticker(src, boxPx, zoom, tx, ty, round, size)
        try {
            for (q in intArrayOf(88, 78, 66, 54, 42)) {
                val bytes = webp(b, q)
                if (bytes.size <= 140_000) return bytes
            }
        } finally { b.recycle() }
    }
    return null
}
