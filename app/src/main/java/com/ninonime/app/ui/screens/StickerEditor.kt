package com.ninonime.app.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.ninonime.app.R
import android.graphics.drawable.BitmapDrawable
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.Media
import com.ninonime.app.data.Sticker
import com.ninonime.app.data.Stickers
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// =====================================================================================================================
// Editor stiker berlapis (seperti pembuat stiker WhatsApp)
//   Lapisan gambar (galeri / stiker lain) & teks: geser, cubit, putar dengan dua jari. Pena & penghapus.
//   Hapus latar otomatis (ML Kit Subject Segmentation). Undo. Bentuk akhir Bebas / Kotak / Bulat.
//   Semua posisi disimpan relatif terhadap sisi kanvas (0..1), jadi gambar di layar = hasil 512×512 yang diunggah.
// =====================================================================================================================

/** Elemen kanvas, digambar berurutan. Penghapus hanya menghapus elemen di bawahnya (yang ditambahkan lebih dulu). */
private sealed class Element

/** Lapisan yang bisa digeser/dicubit/diputar. (cx, cy) = titik tengah, [scale] 1 = ukuran awal, [rot] derajat. */
private abstract class Layer : Element() {
    var cx by mutableFloatStateOf(0.5f)
    var cy by mutableFloatStateOf(0.5f)
    var scale by mutableFloatStateOf(1f)
    var rot by mutableFloatStateOf(0f)
    /** Lebar & tinggi pada scale 1, relatif terhadap sisi kanvas. */
    abstract val bw: Float
    abstract val bh: Float
    /** Gambar berpusat di (0,0) pada kanvas bersisi [s] px. */
    abstract fun draw(c: android.graphics.Canvas, s: Float)
}

private class ImageLayer(bitmap: Bitmap, fit: Float) : Layer() {
    var bitmap by mutableStateOf(bitmap)
    private val aspect = bitmap.width.toFloat() / bitmap.height
    override val bw = if (aspect >= 1f) fit else fit * aspect
    override val bh = if (aspect >= 1f) fit / aspect else fit
    /** Tumpulnya sudut: 0 = siku, 1 = setengah sisi terpendek (sisi pendek jadi bulat penuh). */
    var corner by mutableFloatStateOf(0f)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    override fun draw(c: android.graphics.Canvas, s: Float) {
        val w = bw * s / 2f; val h = bh * s / 2f
        val dst = RectF(-w, -h, w, h)
        if (corner <= 0.001f) { c.drawBitmap(bitmap, null, dst, paint); return }
        val b = bitmap
        val sh = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        sh.setLocalMatrix(Matrix().apply { setRectToRect(RectF(0f, 0f, b.width.toFloat(), b.height.toFloat()), dst, Matrix.ScaleToFit.FILL) })
        val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { shader = sh }
        val r = corner * min(w, h)
        c.drawRoundRect(dst, r, r, p)
    }
}

/**
 * Huruf pilihan untuk teks. File font DISERTAKAN di aplikasi (res/font, lisensi OFL), jadi tampilannya sama di semua HP dan
 * pratinjau berganti benar-benar. "Meme" = Anton, font yang sama dengan stiker meme Rexxa Bot (putih bergaris hitam).
 */
private class FontDef(val name: String, val res: Int)
private val FONT_DEFS = listOf(
    FontDef("Tebal", R.font.poppins_bold), FontDef("Meme", R.font.anton_regular), FontDef("Klasik", R.font.abril_fatface),
    FontDef("Mesin", R.font.space_mono_bold), FontDef("Tulisan", R.font.pacifico), FontDef("Komik", R.font.bangers),
    FontDef("Bebas", R.font.bebas_neue), FontDef("Spidol", R.font.permanent_marker), FontDef("Lobster", R.font.lobster),
)
private object StickerFonts {
    private var app: android.content.Context? = null
    private val cache = HashMap<Int, Typeface>()
    fun init(c: android.content.Context) { app = c.applicationContext }
    fun typeface(i: Int): Typeface {
        val k = i.coerceIn(0, FONT_DEFS.lastIndex)
        cache[k]?.let { return it }
        val t = app?.let { runCatching { ResourcesCompat.getFont(it, FONT_DEFS[k].res) }.getOrNull() } ?: return Typeface.DEFAULT_BOLD
        cache[k] = t
        return t
    }
    val families: List<FontFamily> by lazy { FONT_DEFS.map { FontFamily(Font(it.res)) } }
}
private val STYLES = listOf("Polos", "Latar", "Garis")

/** Teks; diukur sekali pada kanvas acuan 1000 px lalu diskalakan. [style]: 0 polos, 1 berlatar, 2 bergaris tepi. */
/** [outColor] 0 = warna garis otomatis (kontras dengan huruf); [outW] = tebal garis pada kanvas acuan 1000 px (0 = tanpa garis). */
private class TextLayer(text: String, color: Int, font: Int, style: Int, outColor: Int = 0, outW: Float = 14f) : Layer() {
    var text by mutableStateOf(text)
        private set
    var color by mutableIntStateOf(color)
        private set
    var font by mutableIntStateOf(font)
        private set
    var style by mutableIntStateOf(style)
        private set
    var outColor by mutableIntStateOf(outColor)
        private set
    var outW by mutableFloatStateOf(outW)
        private set
    private var fill: StaticLayout? = null
    private var outline: StaticLayout? = null
    private var lw = 0f
    private var lh = 0f
    /** Naik setiap teks diubah, supaya kanvas menggambar ulang. */
    private var version by mutableIntStateOf(0)

    init { build() }

    fun set(text: String, color: Int, font: Int, style: Int, outColor: Int = this.outColor, outW: Float = this.outW) {
        this.text = text; this.color = color; this.font = font; this.style = style; this.outColor = outColor; this.outW = outW; build()
    }

    /** Warna teks di atas latar: hitam untuk latar terang, putih untuk latar gelap. */
    private fun onBg(c: Int): Int {
        val l = 0.299 * android.graphics.Color.red(c) + 0.587 * android.graphics.Color.green(c) + 0.114 * android.graphics.Color.blue(c)
        return if (l > 150) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }

    private fun build() {
        val boxed = style == 1
        val outlined = style == 2 && outW > 0.5f
        val ink = color
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG)
        p.textSize = 92f
        p.typeface = StickerFonts.typeface(font)
        p.color = if (boxed) onBg(ink) else ink
        val width = (text.split('\n').maxOf { p.measureText(it) } + 4f).coerceIn(10f, 860f).toInt()
        fill = StaticLayout.Builder.obtain(text, 0, text.length, p, width).setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build()
        outline = if (outlined) {
            val o = TextPaint(p)
            o.style = Paint.Style.STROKE
            o.strokeWidth = outW
            o.strokeJoin = Paint.Join.ROUND
            o.color = if (outColor != 0) outColor else onBg(ink)
            StaticLayout.Builder.obtain(text, 0, text.length, o, width).setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build()
        } else null
        lw = width.toFloat(); lh = fill!!.height.toFloat()
        version++
    }

    private val pad get() = if (style == 1) 34f else if (style == 2) maxOf(12f, outW / 2f + 6f) else 12f
    override val bw get() = (lw + pad * 2) / 1000f
    override val bh get() = (lh + pad * 2) / 1000f

    override fun draw(c: android.graphics.Canvas, s: Float) {
        if (version < 0) return
        val k = s / 1000f
        c.save()
        c.scale(k, k)
        if (style == 1) {
            val r = 34f
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            bgPaint.color = color
            c.drawRoundRect(RectF(-lw / 2 - pad, -lh / 2 - pad, lw / 2 + pad, lh / 2 + pad), r, r, bgPaint)
        }
        c.translate(-lw / 2, -lh / 2)
        outline?.draw(c)
        fill?.draw(c)
        c.restore()
    }
}

/** Goresan pena (warna) atau penghapus. Titik & lebar relatif terhadap sisi kanvas. */
private class Stroke(val color: Int, val width: Float, val erase: Boolean) : Element() {
    val points = mutableStateListOf<Offset>()
    fun draw(c: android.graphics.Canvas, s: Float) {
        if (points.isEmpty()) return
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; strokeWidth = width * s
            if (erase) xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) else this.color = this@Stroke.color
        }
        if (points.size == 1) {
            p.style = Paint.Style.FILL
            c.drawCircle(points[0].x * s, points[0].y * s, width * s / 2f, p)
            return
        }
        val path = Path()
        path.moveTo(points[0].x * s, points[0].y * s)
        for (i in 1 until points.size) {
            val a = points[i - 1]; val b = points[i]
            path.quadTo(a.x * s, a.y * s, (a.x + b.x) / 2f * s, (a.y + b.y) / 2f * s)
        }
        path.lineTo(points.last().x * s, points.last().y * s)
        c.drawPath(path, p)
    }
}

/** Satu langkah untuk undo. */
private sealed class Op {
    class Added(val e: Element) : Op()
    class Removed(val e: Element, val index: Int) : Op()
    class Moved(val e: Element, val from: Int) : Op()
    class Replaced(val layer: ImageLayer, val old: Bitmap) : Op()
    class Corner(val layer: ImageLayer, val old: Float) : Op()
    class Edited(val layer: TextLayer, val text: String, val color: Int, val font: Int, val style: Int, val outColor: Int, val outW: Float) : Op()
}

/** Gambar semua elemen ke kanvas bersisi [s] px. Penghapus memakai CLEAR di dalam lapisan terpisah. */
private fun renderAll(c: android.graphics.Canvas, s: Float, elements: List<Element>) {
    val sc = c.saveLayer(0f, 0f, s, s, null)
    for (e in elements) when (e) {
        is Layer -> { c.save(); c.translate(e.cx * s, e.cy * s); c.rotate(e.rot); c.scale(e.scale, e.scale); e.draw(c, s); c.restore() }
        is Stroke -> e.draw(c, s)
    }
    c.restoreToCount(sc)
}

/** Pelangi untuk pemilih warna (putih → warna → hitam). */
private val PALETTE = listOf(
    Color.White, Color(0xFFFF3B30), Color(0xFFFF9500), Color(0xFFFFCC00), Color(0xFF34C759), Color(0xFF00C7BE),
    Color(0xFF007AFF), Color(0xFF5856D6), Color(0xFFFF2D55), Color(0xFF8E5A2B), Color.Black,
)

private fun paletteAt(f: Float): Color {
    val x = f.coerceIn(0f, 1f) * (PALETTE.size - 1)
    val i = x.toInt().coerceAtMost(PALETTE.size - 2)
    val t = x - i
    val a = PALETTE[i]; val b = PALETTE[i + 1]
    return Color(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t)
}

/** Bilah warna: ketuk atau geser untuk memilih. */
@Composable
private fun ColorBar(selected: Color, onPick: (Color) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(selected).border(2.dp, Color.White, CircleShape))
        Box(
            Modifier.weight(1f).height(26.dp).clip(CircleShape).background(Brush.horizontalGradient(PALETTE)).border(1.dp, Nn.Line, CircleShape)
                .pointerInput(Unit) { detectTapGestures { onPick(paletteAt(it.x / size.width)) } }
                .pointerInput(Unit) { detectDragGestures { ch, _ -> onPick(paletteAt(ch.position.x / size.width)) } },
        )
    }
}

/** Hapus latar: ML Kit Subject Segmentation (model dari Google Play services). Melempar [ApiError] dengan pesan siap tampil. */
private suspend fun cutOut(b: Bitmap): Bitmap = suspendCancellableCoroutine { cont ->
    val seg = SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundBitmap().build())
    seg.process(InputImage.fromBitmap(b, 0))
        .addOnSuccessListener { r ->
            seg.close()
            val fg = r.foregroundBitmap
            if (fg == null) cont.resumeWithException(ApiError("Objek tidak ditemukan di gambar ini."))
            else cont.resume(fg)
        }
        .addOnFailureListener { e ->
            seg.close()
            val msg = if ((e as? MlKitException)?.errorCode == MlKitException.UNAVAILABLE)
                "Fitur hapus latar sedang diunduh oleh Google Play services. Coba lagi sebentar lagi (butuh internet)."
            else "Hapus latar gagal: ${e.message ?: "coba gambar lain"}"
            cont.resumeWithException(ApiError(msg))
        }
}

private enum class Mode { Move, Pen, Erase }
private enum class Shape(val label: String) { Free("Bebas"), Square("Kotak"), Round("Bulat") }

@Composable
internal fun StickerEditor(onDone: (Sticker) -> Unit, onClose: () -> Unit, initial: android.net.Uri? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val elements = remember { mutableStateListOf<Element>() }
    val history = remember { mutableStateListOf<Op>() }
    var selected by remember { mutableStateOf<Layer?>(null) }
    var mode by remember { mutableStateOf(Mode.Move) }
    var shape by remember { mutableStateOf(Shape.Free) }
    var penColor by remember { mutableStateOf(Color(0xFF34C759)) }
    var penWidth by remember { mutableFloatStateOf(0.022f) }
    var eraseWidth by remember { mutableFloatStateOf(0.06f) }
    var live by remember { mutableStateOf<Stroke?>(null) }
    var wm by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf<String?>(null) }     // teks proses (memuat/hapus latar/menyimpan)
    var editingText by remember { mutableStateOf<TextLayer?>(null) }
    var newText by remember { mutableStateOf(false) }
    var stickerPick by remember { mutableStateOf(false) }
    var cornerEdit by remember { mutableStateOf<ImageLayer?>(null) }   // lapisan yang sedang ditumpulkan sudutnya
    var cornerStart by remember { mutableFloatStateOf(0f) }
    val scroll = rememberScrollState()

    fun add(e: Element) { elements.add(e); history.add(Op.Added(e)); if (e is Layer) selected = e }

    fun addImage(b: Bitmap) {
        val first = elements.none { it is Layer }
        add(ImageLayer(b, if (first) 1f else 0.6f).apply { if (!first) { cx = 0.5f + (elements.size % 4) * 0.04f; cy = cx } })
    }

    fun removeSelected() {
        val l = selected ?: return
        val i = elements.indexOf(l)
        if (i >= 0) { elements.removeAt(i); history.add(Op.Removed(l, i)) }
        selected = null
    }

    fun toFront() {
        val l = selected ?: return
        val i = elements.indexOf(l)
        if (i < 0 || i == elements.lastIndex) return
        elements.removeAt(i); elements.add(l); history.add(Op.Moved(l, i))
    }

    /** Selesai menumpulkan sudut: catat untuk undo bila nilainya berubah. */
    fun endCorner() {
        val l = cornerEdit ?: return
        if (l.corner != cornerStart) history.add(Op.Corner(l, cornerStart))
        cornerEdit = null
    }
    LaunchedEffect(selected, mode) { if (cornerEdit != null && (selected != cornerEdit || mode != Mode.Move)) endCorner() }

    fun undo() {
        cornerEdit = null
        when (val op = history.removeLastOrNull() ?: return) {
            is Op.Added -> { elements.remove(op.e); if (selected == op.e) selected = null }
            is Op.Removed -> elements.add(op.index.coerceIn(0, elements.size), op.e)
            is Op.Moved -> { elements.remove(op.e); elements.add(op.from.coerceIn(0, elements.size), op.e) }
            is Op.Replaced -> op.layer.bitmap = op.old
            is Op.Corner -> op.layer.corner = op.old
            is Op.Edited -> op.layer.set(op.text, op.color, op.font, op.style, op.outColor, op.outW)
        }
    }

    fun loadUri(uri: android.net.Uri) {
        scope.launch {
            if (Media.sizeOf(ctx, uri) > Media.MAX_SOURCE_BYTES) {
                com.ninonime.app.ui.common.NnToast.show("Gambar terlalu besar, maksimal 30 MB."); return@launch
            }
            busy = "Memuat gambar…"
            val b = withContext(Dispatchers.IO) { Media.loadBitmap(ctx, uri, 1400) }
            busy = null
            if (b == null) com.ninonime.app.ui.common.NnToast.show("Gambar tidak bisa dibuka.") else { mode = Mode.Move; addImage(b) }
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) loadUri(uri) }
    LaunchedEffect(Unit) { if (initial != null) loadUri(initial) else pick.launch("image/*") }

    fun hit(p: Offset, s: Float): Layer? {
        for (e in elements.asReversed()) {
            val l = e as? Layer ?: continue
            val dx = p.x - l.cx * s; val dy = p.y - l.cy * s
            val r = Math.toRadians(-l.rot.toDouble())
            val x = (dx * cos(r) - dy * sin(r)).toFloat() / l.scale
            val y = (dx * sin(r) + dy * cos(r)).toFloat() / l.scale
            val slack = 18f * density.density / l.scale
            if (abs(x) <= l.bw * s / 2 + slack && abs(y) <= l.bh * s / 2 + slack) return l
        }
        return null
    }

    fun cutOutSelected() {
        val l = (selected as? ImageLayer) ?: (elements.lastOrNull { it is ImageLayer } as? ImageLayer)
        if (l == null) { com.ninonime.app.ui.common.NnToast.show("Tambahkan gambar dulu."); return }
        busy = "Menghapus latar…"
        scope.launch {
            try {
                val old = l.bitmap
                val fg = cutOut(old)
                l.bitmap = fg; history.add(Op.Replaced(l, old)); selected = l
            } catch (e: Exception) { com.ninonime.app.ui.common.NnToast.show(e.message ?: "Hapus latar gagal.") }
            busy = null
        }
    }

    fun save() {
        if (elements.none { it is Layer || (it is Stroke && !it.erase) }) { com.ninonime.app.ui.common.NnToast.show("Stiker masih kosong."); return }
        val snapshot = elements.toList(); val sh = shape
        selected = null
        busy = "Menyimpan stiker…"
        scope.launch {
            val stage = java.util.concurrent.atomic.AtomicReference("mengompres gambar")
            try {
                // kompres di thread sendiri (tidak ikut terhenti bila lewat batas waktu) dan tunggu paling lama 40 dtk
                val job = kotlinx.coroutines.CoroutineScope(Dispatchers.Default).async { encode(snapshot, sh) }
                val bytes = kotlinx.coroutines.withTimeout(40_000) { job.await() } ?: throw ApiError("Stiker terlalu rumit, coba sederhanakan.")
                stage.set("mengunggah ke server")
                // Unggah + daftar juga di scope sendiri: permintaan Supabase memakai OkHttp execute() yang memblokir thread dan tidak bisa
                // dibatalkan, jadi withTimeout langsung di atasnya tidak pernah memutus. await() bisa, thread-nya selesai sendiri di latar.
                val up = kotlinx.coroutines.CoroutineScope(Dispatchers.IO).async { Stickers.create(bytes, wm, tags) { stage.set(it) } }
                val s = kotlinx.coroutines.withTimeout(70_000) { up.await() }
                com.ninonime.app.ui.common.NnToast.show("Stiker tersimpan")
                onDone(s)
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                com.ninonime.app.ui.common.NnToast.show("Terlalu lama saat ${stage.get()}. Periksa koneksi lalu coba lagi.")
            } catch (e: Exception) { com.ninonime.app.ui.common.NnToast.show(e.message ?: "Gagal membuat stiker.") }
            busy = null
        }
    }

    Dialog(onDismissRequest = { if (busy == null) onClose() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Nn.Bg)) {
        Column(Modifier.fillMaxSize().background(Nn.Bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
            // ---- atas ----
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn("x", "Tutup", enabled = busy == null, onClick = onClose)
                Text("Buat Stiker", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 4.dp))
                IconBtn("undo", "Urungkan", enabled = history.isNotEmpty() && busy == null) { undo() }
                Spacer(Modifier.width(6.dp))
                Text(
                    "Simpan", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White,
                    modifier = Modifier.clip(CircleShape).background(if (busy == null) Nn.Red else Nn.S2).clickable(enabled = busy == null) { save() }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                )
            }

            // ---- kanvas + alat (bisa digulir bila layar pendek) ----
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                // sisakan ±220dp untuk baris konteks, alat, dan watermark supaya semuanya muat tanpa terpotong
                val side = min(maxWidth.value - 24f, maxHeight.value - 275f).coerceAtLeast(200f).dp
                Column(Modifier.fillMaxSize().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(4.dp))
                Box(Modifier.size(side).clip(RoundedCornerShape(18.dp)).drawBehind { checker(this.size) }) {
                    Canvas(
                        Modifier.fillMaxSize()
                            .pointerInput(mode) {
                                val s = size.width.toFloat()
                                if (mode == Mode.Move) awaitEachGesture {
                                    val down = awaitFirstDown()
                                    val target = hit(down.position, s)
                                    val wasSelected = target != null && target == selected
                                    selected = target
                                    var moved = 0f
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        if (ev.changes.none { it.pressed }) break
                                        val l = target ?: continue
                                        val pan = ev.calculatePan(); val z = ev.calculateZoom(); val r = ev.calculateRotation()
                                        moved += abs(pan.x) + abs(pan.y) + abs(z - 1f) * 100f + abs(r)
                                        l.cx = (l.cx + pan.x / s).coerceIn(-0.2f, 1.2f)
                                        l.cy = (l.cy + pan.y / s).coerceIn(-0.2f, 1.2f)
                                        l.scale = (l.scale * z).coerceIn(0.1f, 8f)
                                        l.rot += r
                                        ev.changes.forEach { if (it.positionChange() != Offset.Zero) it.consume() }
                                    }
                                    // ketuk teks yang sudah terpilih → ubah teks
                                    if (wasSelected && moved < 6f && target is TextLayer) editingText = target
                                } else awaitEachGesture {
                                    val down = awaitFirstDown()
                                    val st = if (mode == Mode.Pen) Stroke(penColor.toArgb(), penWidth, false) else Stroke(0, eraseWidth, true)
                                    st.points.add(Offset(down.position.x / s, down.position.y / s))
                                    live = st
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!ch.pressed) break
                                        st.points.add(Offset(ch.position.x / s, ch.position.y / s))
                                        ch.consume()
                                    }
                                    live = null
                                    add(st)
                                }
                            },
                    ) {
                        val s = size.width
                        drawIntoCanvas { cv ->
                            val nc = cv.nativeCanvas
                            val all = if (live != null) elements + live!! else elements.toList()
                            renderAll(nc, s, all)
                            // garis bentuk akhir
                            val guide = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                style = Paint.Style.STROKE; strokeWidth = 2f * density.density; color = Nn.Gold.copy(alpha = 0.7f).toArgb()
                                pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f)
                            }
                            when (shape) {
                                Shape.Round -> nc.drawCircle(s / 2, s / 2, s / 2 - 2, guide)
                                Shape.Square -> nc.drawRoundRect(RectF(2f, 2f, s - 2, s - 2), s * 0.09f, s * 0.09f, guide)
                                Shape.Free -> Unit
                            }
                            // bingkai lapisan terpilih
                            val l = selected
                            if (l != null && mode == Mode.Move && l in elements) {
                                nc.save(); nc.translate(l.cx * s, l.cy * s); nc.rotate(l.rot)
                                val w = l.bw * s * l.scale / 2 + 6; val h = l.bh * s * l.scale / 2 + 6
                                nc.drawRect(-w, -h, w, h, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    style = Paint.Style.STROKE; strokeWidth = 1.5f * density.density; color = android.graphics.Color.WHITE
                                    pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
                                })
                                nc.restore()
                            }
                        }
                    }
                    if (elements.isEmpty() && busy == null) Column(
                        Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(NnIcons.get("image", 2f), null, tint = Nn.Mu, modifier = Modifier.size(30.dp))
                        Text("Tambahkan gambar, teks, coretan, atau stiker lain di bawah.", fontSize = 12.5.sp, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                    }
                    busy?.let { b ->
                        Column(Modifier.fillMaxSize().background(Color(0x99000000)), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                            Text(b, fontSize = 13.sp, color = Color.White, modifier = Modifier.padding(top = 10.dp))
                        }
                    }
                }

            // ---- baris konteks ----
            Box(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 14.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                when (mode) {
                    Mode.Pen -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ColorBar(penColor, { penColor = it })
                        WidthRow("Tebal", penWidth, 0.006f..0.07f, { penWidth = it }) { mode = Mode.Move }
                    }
                    Mode.Erase -> WidthRow("Ukuran penghapus", eraseWidth, 0.02f..0.2f, { eraseWidth = it }) { mode = Mode.Move }
                    Mode.Move -> {
                        val l = selected?.takeIf { it in elements }
                        val ce = cornerEdit
                        if (ce != null && ce == l) WidthRow("Tumpul", ce.corner, 0f..1f, { ce.corner = it }) { endCorner() }
                        else if (l == null) Text(
                            "Ketuk lapisan untuk memilih. Geser, cubit, dan putar dengan dua jari.",
                            fontSize = 12.sp, color = Nn.Mu, textAlign = TextAlign.Center,
                        ) else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (l is ImageLayer) Chip("Hapus latar", "sparkle", Nn.Gold) { cutOutSelected() }
                            if (l is ImageLayer) Chip("Tumpulkan", "square", Nn.Tx) { cornerStart = l.corner; cornerEdit = l }
                            if (l is TextLayer) Chip("Ubah teks", "pen", Nn.Tx) { editingText = l }
                            Chip("Ke depan", "layers", Nn.Tx) { toFront() }
                            Chip("Hapus", "trash", Nn.RedT) { removeSelected() }
                        }
                    }
                }
            }

            // ---- alat ----
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                Tool("image", "Gambar", false) { pick.launch("image/*") }
                Tool("text", "Teks", false) { mode = Mode.Move; newText = true }
                Tool("pen", "Pena", mode == Mode.Pen) { selected = null; mode = if (mode == Mode.Pen) Mode.Move else Mode.Pen }
                Tool("eraser", "Penghapus", mode == Mode.Erase) { selected = null; mode = if (mode == Mode.Erase) Mode.Move else Mode.Erase }
                Tool("smile", "Stiker", false) { stickerPick = true }
                Tool(if (shape == Shape.Round) "circle" else "square", shape.label, shape != Shape.Free) {
                    shape = Shape.entries[(shape.ordinal + 1) % Shape.entries.size]
                }
            }
            NnField(
                "", wm, { if (it.length <= 40) wm = it }, Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                placeholder = "Watermark (kosong = Ninokuu • username)",
            )
            NnField(
                "", tags, { if (it.length <= 80) tags = it }, Modifier.padding(horizontal = 14.dp).padding(bottom = 10.dp),
                placeholder = "Kata kunci pencarian, mis. Nino",
            )
                // ruang ekstra agar bagian bawah tetap bisa digulir ke atas di HP yang bilah navigasinya menutupi layar
                Spacer(Modifier.height(80.dp))
                }
            }
        }
        // Dialog = jendela sendiri di atas layar utama, jadi toast layar utama tertutup: pasang tuan rumah toast di sini juga
        com.ninonime.app.ui.common.NnToastHost(bottomPad = 24.dp)
        }
    }

    // ---- teks: tambah baru / ubah ----
    if (newText || editingText != null) {
        val l = editingText
        TextSheet(
            init = l?.let { TextDraft(it.text, Color(it.color), it.font, it.style, it.outColor, it.outW) } ?: TextDraft("", Color.White, 0, 1, 0, 14f),
            onDone = { d ->
                if (d.text.isNotBlank()) {
                    if (l == null) add(TextLayer(d.text.trim(), d.color.toArgb(), d.font, d.style, d.outColor, d.outW).apply { cy = 0.2f })
                    else { history.add(Op.Edited(l, l.text, l.color, l.font, l.style, l.outColor, l.outW)); l.set(d.text.trim(), d.color.toArgb(), d.font, d.style, d.outColor, d.outW) }
                }
                newText = false; editingText = null
            },
            onCancel = { newText = false; editingText = null },
        )
    }

    // ---- tempel stiker lain ----
    if (stickerPick) StickerPanel(
        onPick = { s ->
            stickerPick = false
            busy = "Memuat stiker…"
            scope.launch {
                val b = runCatching {
                    val r = ctx.imageLoader.execute(ImageRequest.Builder(ctx).data(s.url).allowHardware(false).build())
                    val d = (r as? SuccessResult)?.drawable
                    ((d as? BitmapDrawable)?.bitmap ?: d?.toBitmap())?.copy(Bitmap.Config.ARGB_8888, false)
                }.getOrNull()
                busy = null
                if (b == null) com.ninonime.app.ui.common.NnToast.show("Stiker tidak bisa dimuat.") else { mode = Mode.Move; addImage(b) }
            }
        },
        onClose = { stickerPick = false }, canCreate = false,
    )
}

/** Petak abu-abu tanda bagian transparan. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.checker(sz: Size) {
    val cell = 14.dp.toPx()
    drawRect(Color(0xFF1B2230))
    var y = 0f; var row = 0
    while (y < sz.height) {
        var x = if (row % 2 == 0) 0f else cell
        while (x < sz.width) { drawRect(Color(0xFF242D3D), Offset(x, y), Size(cell, cell)); x += cell * 2 }
        y += cell; row++
    }
}

/** Hasil akhir: 512×512 (turun ke 384/320 bila perlu), dipotong sesuai bentuk, WebP ≤ 140 KB. */
private fun encode(elements: List<Element>, shape: Shape): ByteArray? {
    for (size in intArrayOf(512, 384, 320)) {
        val raw = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        renderAll(android.graphics.Canvas(raw), size.toFloat(), elements)
        val out = if (shape == Shape.Free) raw else {
            val o = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(raw, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
            val c = android.graphics.Canvas(o)
            if (shape == Shape.Round) c.drawCircle(size / 2f, size / 2f, size / 2f, p)
            else { val r = size * 0.09f; c.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), r, r, p) }
            raw.recycle(); o
        }
        try {
            for (q in intArrayOf(88, 78, 66, 54, 42)) {
                val bytes = Media.webp(out, q)
                if (bytes.size <= 140_000) return bytes
            }
        } finally { out.recycle() }
    }
    return null
}

private class TextDraft(val text: String, val color: Color, val font: Int, val style: Int, val outColor: Int, val outW: Float)

/** Lembar penulis teks: huruf, gaya (polos/latar/garis), warna. Pratinjau langsung memakai huruf & warnanya. */
@Composable
private fun TextSheet(init: TextDraft, onDone: (TextDraft) -> Unit, onCancel: () -> Unit) {
    var text by remember { mutableStateOf(init.text) }
    var color by remember { mutableStateOf(init.color) }
    var font by remember { mutableIntStateOf(init.font) }
    var style by remember { mutableIntStateOf(init.style) }
    var outColor by remember { mutableIntStateOf(init.outColor) }
    var outW by remember { mutableFloatStateOf(init.outW) }
    val ctx = LocalContext.current
    remember { StickerFonts.init(ctx) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xE6070A10)).statusBarsPadding().navigationBarsPadding().imePadding().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Batal", fontSize = 14.sp, color = Nn.Mu, modifier = Modifier.clip(CircleShape).clickable(onClick = onCancel).padding(10.dp))
                Spacer(Modifier.weight(1f))
                Text(
                    "Selesai", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White,
                    modifier = Modifier.clip(CircleShape).background(Nn.Red).clickable { onDone(TextDraft(text, color, font, style, outColor, outW)) }.padding(horizontal = 16.dp, vertical = 9.dp),
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth().heightIn(min = 90.dp), contentAlignment = Alignment.Center) {
                val bg = style == 1
                val lum = 0.299f * color.red + 0.587f * color.green + 0.114f * color.blue
                val fg = if (bg) (if (lum > 0.59f) Color.Black else Color.White) else color
                val fam = StickerFonts.families[font.coerceIn(0, FONT_DEFS.lastIndex)]
                val outCol = if (outColor != 0) Color(outColor) else if (lum > 0.59f) Color.Black else Color.White
                val outPx = with(androidx.compose.ui.platform.LocalDensity.current) { (outW * 30f / 92f).sp.toPx() }
                BasicTextField(
                    value = text, onValueChange = { if (it.length <= 80) text = it },
                    textStyle = TextStyle(fontFamily = fam, fontWeight = FontWeight.Normal, fontSize = 30.sp, color = fg, textAlign = TextAlign.Center),
                    cursorBrush = SolidColor(Nn.Gold),
                    modifier = Modifier.focusRequester(focus)
                        .then(if (bg) Modifier.clip(RoundedCornerShape(12.dp)).background(color) else Modifier)
                        .then(if (style == 2 && outW <= 0.5f) Modifier.border(1.dp, Nn.Line, RoundedCornerShape(12.dp)) else Modifier)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.Center) {
                            // garis tepi: salinan teks bergaris di belakang huruf, persis seperti yang digambar ke stiker
                            if (style == 2 && outW > 0.5f && text.isNotEmpty()) Text(
                                text, color = outCol, fontFamily = fam, fontWeight = FontWeight.Normal, fontSize = 30.sp, textAlign = TextAlign.Center,
                                style = TextStyle(drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = outPx, join = androidx.compose.ui.graphics.StrokeJoin.Round)),
                            )
                            if (text.isEmpty()) Text("Tulis teks", fontSize = 30.sp, color = fg.copy(alpha = 0.45f), fontFamily = fam, fontWeight = FontWeight.Normal)
                            inner()
                        }
                    },
                )
            }
            // kontrol bisa digulir (garis tepi + keyboard membuat ruang sempit); pratinjau tetap kebagian ruang
            Column(Modifier.weight(1.6f, fill = false).verticalScroll(rememberScrollState())) {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FONT_DEFS.forEachIndexed { i, f ->
                        Pill(f.name, font == i, StickerFonts.families[i]) { font = i }
                    }
                }
                Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    STYLES.forEachIndexed { i, name -> Pill(name, style == i, null) { style = i } }
                }
                // garis tepi sendiri: warna (atau otomatis) dan tebalnya
                if (style == 2) {
                    Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Garis", fontSize = 12.sp, color = Nn.Mu)
                        Pill("Otomatis", outColor == 0, null) { outColor = 0 }
                        ColorBar(if (outColor != 0) Color(outColor) else if (0.299f * color.red + 0.587f * color.green + 0.114f * color.blue > 0.59f) Color.Black else Color.White,
                            { outColor = it.toArgb() }, Modifier.weight(1f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Tebal garis", fontSize = 12.sp, color = Nn.Mu)
                        Slider(
                            outW, { outW = it }, valueRange = 0f..30f, modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(thumbColor = Nn.Gold, activeTrackColor = Nn.Gold, inactiveTrackColor = Nn.S2),
                        )
                        Text(if (outW <= 0.5f) "Mati" else "${outW.toInt()}", fontSize = 12.sp, color = Nn.Mu)
                    }
                }
                Text("Warna huruf", fontSize = 12.sp, color = Nn.Mu, modifier = Modifier.padding(bottom = 2.dp))
                ColorBar(color, { color = it }, Modifier.padding(bottom = 6.dp))
            }
        }
    }
}

@Composable
private fun Pill(label: String, on: Boolean, family: FontFamily?, onClick: () -> Unit) {
    Text(
        label, fontSize = 13.sp, fontWeight = if (family != null) FontWeight.Normal else FontWeight.SemiBold, fontFamily = family, color = if (on) Color.White else Nn.Mu,
        modifier = Modifier.clip(CircleShape).background(if (on) Nn.Red else Nn.S1).border(1.dp, if (on) Nn.Red else Nn.Line, CircleShape)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

@Composable
private fun WidthRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, onDone: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, fontSize = 12.sp, color = Nn.Mu)
        Slider(
            value, onChange, valueRange = range, modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = Nn.Gold, activeTrackColor = Nn.Gold, inactiveTrackColor = Nn.S2),
        )
        Text(
            "Selesai", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Nn.Gold,
            modifier = Modifier.clip(CircleShape).clickable(onClick = onDone).padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun Chip(label: String, icon: String, tint: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(NnIcons.get(icon, 2f), null, tint = tint, modifier = Modifier.size(16.dp))
        Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = tint)
    }
}

@Composable
private fun Tool(icon: String, label: String, on: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(if (on) Nn.Gold.copy(alpha = 0.18f) else Nn.S1)
                .border(1.dp, if (on) Nn.Gold else Nn.Line, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(NnIcons.get(icon, 2f), label, tint = if (on) Nn.Gold else Nn.Tx, modifier = Modifier.size(20.dp)) }
        Text(label, fontSize = 10.5.sp, color = if (on) Nn.Gold else Nn.Mu, modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
private fun IconBtn(icon: String, desc: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(NnIcons.get(icon, 2.2f), desc, tint = if (enabled) Nn.Tx else Nn.Mu.copy(alpha = 0.4f), modifier = Modifier.size(19.dp))
    }
}
