package com.ninonime.app.ui.common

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

/** Latar Chat Publik pilihan pengguna; disamakan dengan akunnya lewat `SettingsSync`, jadi sama di HP dan PC. */
object ChatWalls {
    private const val KEY = "chat_wall"
    var now by mutableStateOf(ChatWall.DOODLE); private set
    fun load() { now = ChatWall.of(runCatching { Supa.prefs().getString(KEY, null) }.getOrNull()) }
    fun pick(w: ChatWall) { now = w; Supa.prefs().edit().putString(KEY, w.id).apply() }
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
internal fun ChatWallpaper(wall: ChatWall, moving: Boolean, modifier: Modifier = Modifier, view: Float? = null, awake: suspend () -> Unit = {}) {
    val tall = remember { Tallest() }
    Box(
        modifier.clipToBounds().layout { m, c ->
            if (c.maxWidth != tall.w) { tall.w = c.maxWidth; tall.h = 0 }
            tall.h = maxOf(tall.h, c.maxHeight)
            val p = m.measure(Constraints.fixed(c.maxWidth, tall.h))
            layout(c.maxWidth, c.maxHeight) { p.place(0, 0) }
        },
    ) {
        Crossfade(wall, Modifier.fillMaxSize(), tween(420), label = "latar") { w ->
            Box(Modifier.fillMaxSize()) {
                Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) { paint(view) { p, x, y -> ChatWallArt.back(w, p, x, y) } }
                if (w.moves) Moving(w, moving, view, awake)
            }
        }
    }
}

@Composable
private fun Moving(w: ChatWall, moving: Boolean, view: Float?, awake: suspend () -> Unit) {
    val clock = remember { mutableFloatStateOf(2f) }
    val rest by rememberUpdatedState(awake)
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        val from = clock.floatValue; val start = withFrameNanos { it }
        while (true) { rest(); clock.floatValue = (from + (withFrameNanos { it } - start) / 1e9f) % 3_600f; delay(22) }
    }
    Canvas(Modifier.fillMaxSize()) { val t = clock.floatValue; paint(view) { p, x, y -> ChatWallArt.front(w, p, x, y, t) } }
}
