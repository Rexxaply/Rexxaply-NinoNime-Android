package com.ninonime.app.ui.common

import com.ninonime.app.ui.screens.rememberFxTick
import com.ninonime.app.ui.screens.fxTick
import com.ninonime.app.ui.screens.LocalFxOn
import com.ninonime.app.data.WallMotion
import com.ninonime.app.data.OwnWall
import com.ninonime.app.data.BubbleFeat
import com.ninonime.app.data.BubbleArt
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import com.ninonime.app.data.ChatWall
import com.ninonime.app.data.ChatWallArt
import com.ninonime.app.data.Supa
import com.ninonime.app.data.WallPen
import kotlinx.coroutines.delay
import java.util.concurrent.ConcurrentHashMap

/**
 * Latar Chat Publik pilihan pengguna: salah satu [ChatWall], buatan sendiri ([own]), atau foto ([photo]). Dua yang pertama disamakan dengan akunnya lewat
 * `SettingsSync`, jadi sama di HP dan PC. Fotonya hanya ada di perangkat ini dan tidak pernah dikirim ke mana pun.
 */
object ChatWalls {
    private const val KEY = "chat_wall"
    private const val OWN = "chat_wall_own"
    private const val DRAFT = "chat_wall_draft"
    private const val PHOTO = "chat_wall_photo"
    private const val DIM = "chat_wall_dim"
    var now by mutableStateOf(ChatWall.DOODLE); private set
    var own by mutableStateOf<OwnWall?>(null); private set
    /** Fotonya sedang dipakai; gambarnya sendiri dimuat masing-masing aplikasi ke [photo]. */
    var photoOn by mutableStateOf(false); private set
    var photo by mutableStateOf<ImageBitmap?>(null)
    /** Seberapa redup fotonya, 0 sampai 90 persen. */
    var dim by mutableIntStateOf(45); private set
    /** Buatan sendiri yang terakhir, untuk diubah lagi. */
    val draft: OwnWall get() = own ?: OwnWall.parse(Supa.prefs().getString(DRAFT, null)) ?: OwnWall.START

    fun load() {
        val p = Supa.prefs()
        now = ChatWall.of(runCatching { p.getString(KEY, null) }.getOrNull()); own = OwnWall.parse(p.getString(OWN, null)); photoOn = p.getBoolean(PHOTO, false); dim = p.getInt(DIM, 45).coerceIn(0, 90)
    }
    fun pick(w: ChatWall) { now = w; own = null; photoOn = false; Supa.prefs().edit().putString(KEY, w.id).putString(OWN, "").putBoolean(PHOTO, false).apply() }
    fun pick(o: OwnWall) { own = o; photoOn = false; Supa.prefs().edit().putString(OWN, o.code).putString(DRAFT, o.code).putBoolean(PHOTO, false).apply() }
    fun usePhoto(b: ImageBitmap?) { if (b != null) photo = b; photoOn = photo != null; Supa.prefs().edit().putBoolean(PHOTO, photoOn).apply() }
    fun dropPhoto() { photo = null; photoOn = false; Supa.prefs().edit().putBoolean(PHOTO, false).apply() }
    fun shade(v: Int, save: Boolean) { dim = v.coerceIn(0, 90); if (save) Supa.prefs().edit().putInt(DIM, dim).apply() }
}

private val paths = ConcurrentHashMap<String, Path>()
private val lights = ConcurrentHashMap<Int, Brush>()
private fun rgb(c: Int) = Color(0xFF000000.toInt() or c)

/** Menggambar [ChatWallArt] di layar; satuannya sudah diperbesar oleh pemanggilnya, jadi angkanya tetap dp. */
private class ScreenPen(private val d: DrawScope, private val w: Float, private val h: Float) : WallPen {
    override fun sky(stops: List<Pair<Float, Int>>, slant: Float) = d.drawRect(Brush.linearGradient(*stops.map { it.first to rgb(it.second) }.toTypedArray(), start = Offset.Zero, end = Offset(w * slant, h)), Offset.Zero, Size(w, h))
    override fun glow(x: Float, y: Float, r: Float, color: Int, a: Float) {
        // satu cahaya berjari-jari 1 per warna, tinggal dibesarkan: tidak membuat gradien baru tiap bingkai
        val b = lights.getOrPut(color) { Brush.radialGradient(listOf(rgb(color), rgb(color).copy(alpha = 0f)), Offset.Zero, 1f) }
        d.withTransform({ translate(x, y); scale(r, r, Offset.Zero) }) { drawCircle(b, 1f, Offset.Zero, alpha = a.coerceIn(0f, 1f)) }
    }
    override fun dot(x: Float, y: Float, r: Float, color: Int, a: Float) = d.drawCircle(rgb(color), r, Offset(x, y), alpha = a.coerceIn(0f, 1f))
    override fun ring(x: Float, y: Float, r: Float, width: Float, color: Int, a: Float) { if (r > 0f) d.drawCircle(rgb(color), r, Offset(x, y), alpha = a.coerceIn(0f, 1f), style = Stroke(width)) }
    override fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float, color: Int, a: Float) = d.drawLine(rgb(color), Offset(x1, y1), Offset(x2, y2), width, StrokeCap.Round, alpha = a.coerceIn(0f, 1f))
    override fun box(x: Float, y: Float, w: Float, h: Float, color: Int, a: Float) = d.drawRect(rgb(color), Offset(x, y), Size(w, h), alpha = a.coerceIn(0f, 1f))
    override fun area(p: FloatArray, color: Int, a: Float, smooth: Boolean) {
        val path = Path(); path.moveTo(p[0], p[1]); val end = p.size - 2
        if (smooth) { for (i in 2 until end step 2) path.quadraticTo(p[i], p[i + 1], (p[i] + p[i + 2]) / 2, (p[i + 1] + p[i + 3]) / 2); path.lineTo(p[end], p[end + 1]) }
        else for (i in 2..end step 2) path.lineTo(p[i], p[i + 1])
        path.close(); d.drawPath(path, rgb(color), a.coerceIn(0f, 1f))
    }
    override fun art(d: String, x: Float, y: Float, turn: Float, scale: Float, color: Int, a: Float, stroke: Float) {
        val path = paths.getOrPut(d) { PathParser().parsePathString(d).toPath() }
        this.d.withTransform({ translate(x, y); rotate(turn, Offset.Zero); scale(scale, scale, Offset.Zero); translate(-12f, -12f) }) {
            if (stroke > 0f) drawPath(path, rgb(color), a, Stroke(stroke / scale, cap = StrokeCap.Round, join = StrokeJoin.Round)) else drawPath(path, rgb(color), a.coerceIn(0f, 1f))
        }
    }
}

private fun DrawScope.paint(view: Float?, draw: (WallPen, Float, Float) -> Unit) {
    val u = if (view != null) size.width / view else density
    if (u <= 0f) return
    val w = size.width / u; val h = size.height / u
    scale(u, u, Offset.Zero) { draw(ScreenPen(this, w, h), w, h) }
}

private class Tallest { var w = 0; var h = 0 }

/**
 * Latar chat [wall] memenuhi tempatnya. [view] = lebar pemandangan dalam dp untuk pratinjau kecil; null = ukuran sebenarnya. [moving] = yang bergerak
 * boleh bergerak (sekitar 30 gambar per detik), [awake] ditunggu tiap langkah; PC memakainya untuk berhenti selagi jendelanya tidak terlihat.
 * Bagian yang diam digambar sekali lalu disimpan, dan tingginya tidak ikut menyusut saat papan ketik muncul.
 */
@Composable
internal fun ChatWallpaper(wall: ChatWall, moving: Boolean, modifier: Modifier = Modifier, view: Float? = null, awake: suspend () -> Unit = {}) = Wallpaper(wall, moving, modifier, view, awake)

/** Latar buatan sendiri; lihat [ChatWallpaper]. */
@Composable
internal fun OwnWallpaper(o: OwnWall, moving: Boolean, modifier: Modifier = Modifier, view: Float? = null, awake: suspend () -> Unit = {}) = Wallpaper(o, moving, modifier, view, awake)

/** Latar yang sedang dipakai di layar chat. */
@Composable
internal fun ChatBackdrop(moving: Boolean, modifier: Modifier = Modifier, awake: suspend () -> Unit = {}) {
    val photo = ChatWalls.photo
    if (ChatWalls.photoOn && photo != null) PhotoWall(photo, ChatWalls.dim, modifier) else Wallpaper(ChatWalls.own ?: ChatWalls.now, moving, modifier, null, awake)
}

/** Foto memenuhi tempatnya, diredupkan [dim] persen supaya tulisannya terbaca. */
@Composable
internal fun PhotoWall(photo: ImageBitmap, dim: Int, modifier: Modifier = Modifier) = Steady(modifier) {
    Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
    Box(Modifier.fillMaxSize().background(Color(0xFF05070C).copy(alpha = dim / 100f)))
}

/** Tingginya tidak ikut menyusut saat papan ketik muncul. */
@Composable
private fun Steady(modifier: Modifier, content: @Composable () -> Unit) {
    val tall = remember { Tallest() }
    Box(
        modifier.clipToBounds().layout { m, c ->
            if (c.maxWidth != tall.w) { tall.w = c.maxWidth; tall.h = 0 }
            tall.h = maxOf(tall.h, c.maxHeight)
            val p = m.measure(Constraints.fixed(c.maxWidth, tall.h))
            layout(c.maxWidth, c.maxHeight) { p.place(0, 0) }
        },
    ) { content() }
}

/** [look] = [ChatWall] atau [OwnWall]. */
@Composable
private fun Wallpaper(look: Any, moving: Boolean, modifier: Modifier, view: Float?, awake: suspend () -> Unit) = Steady(modifier) {
    Crossfade(look, Modifier.fillMaxSize(), tween(420), label = "latar") { w ->
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) { paint(view) { p, x, y -> if (w is OwnWall) ChatWallArt.back(w, p, x, y) else ChatWallArt.back(w as ChatWall, p, x, y) } }
            if (if (w is OwnWall) w.motion != WallMotion.NONE else (w as ChatWall).moves) Moving(w, moving, view, awake)
        }
    }
}

@Composable
private fun Moving(w: Any, moving: Boolean, view: Float?, awake: suspend () -> Unit) {
    val clock = remember { mutableFloatStateOf(2f) }
    val rest by rememberUpdatedState(awake)
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        val from = clock.floatValue; val start = withFrameNanos { it }
        while (true) { rest(); clock.floatValue = (from + (withFrameNanos { it } - start) / 1e9f) % 3_600f; delay(22) }
    }
    Canvas(Modifier.fillMaxSize()) { val t = clock.floatValue; paint(view) { p, x, y -> if (w is OwnWall) ChatWallArt.front(w.motion, p, x, y, t) else ChatWallArt.front(w as ChatWall, p, x, y, t) } }
}

/** Warna tulisan di bubble yang bahannya kertas terang ([BubbleFeat.paper]). */
internal object Paper { val INK = Color(0xFF1A1C24); val MUTE = Color(0xFF6A6570); val NAME = Color(0xFF9A4B00); val TAG = Color(0xFF1B57B5); val QUOTE = Color(0xF0282C3A) }

/**
 * Bubble gratis [f]: isi, adegan di dalamnya, garis tepi, dan hiasan yang boleh keluar sedikit dari tepinya, jadi jangan dipotong. [mark] = garis
 * sorotan. Bergerak mengikuti `FxClock` (satu jam untuk semua bubble) hanya selama [moving] dan `LocalFxOn`; yang diulang hanya gambarnya.
 */
@Composable
internal fun Modifier.featBubble(f: BubbleFeat, mark: Color? = null, moving: Boolean = true): Modifier {
    val tick = if (moving) rememberFxTick() else null; val on = LocalFxOn.current
    return drawWithCache {
        val w = size.width / density; val h = size.height / density; val p = BubbleArt.outline(f.shape, w, h)
        val shape = Path().apply { moveTo(p[0] * density, p[1] * density); for (i in 2 until p.size step 2) lineTo(p[i] * density, p[i + 1] * density); close() }
        val fill = Brush.verticalGradient(listOf(rgb(f.top), rgb(f.low))); val edge = Brush.verticalGradient(listOf(rgb(f.edge), rgb(f.edge2)))
        // tiap bubble mulai dari saat yang berbeda supaya tidak bergerak serempak
        val shift = (w * .71f + h * 1.37f) % 23f
        val line = Stroke(f.width.dp.toPx(), join = StrokeJoin.Round); val hit = Stroke((f.width + .8f).dp.toPx(), join = StrokeJoin.Round)
        onDrawBehind {
            // mulai dari saat yang adegannya lengkap; diulang tiap jam supaya hitungannya tetap halus
            val t = BubbleArt.STILL + if (tick == null) 0f else shift + fxTick(tick, on) % 90_000 * .04f
            paint(null) { pen, a, b -> BubbleArt.under(f, pen, a, b, t) }
            drawPath(shape, fill)
            clipPath(shape) { paint(null) { pen, a, b -> BubbleArt.inside(f, pen, a, b, t) } }
            if (mark != null) drawPath(shape, mark, style = hit) else drawPath(shape, edge, style = line)
            paint(null) { pen, a, b -> BubbleArt.over(f, pen, a, b, t) }
        }
    }
}
