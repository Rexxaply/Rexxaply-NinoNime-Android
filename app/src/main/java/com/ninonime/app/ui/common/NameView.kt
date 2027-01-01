package com.ninonime.app.ui.common

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.NameBox
import com.ninonime.app.data.NameFont
import com.ninonime.app.data.NameFxArt
import com.ninonime.app.data.NameLook
import com.ninonime.app.data.NameLooks
import com.ninonime.app.data.NamePen
import com.ninonime.app.ui.screens.LocalFxOn
import com.ninonime.app.ui.screens.fxTick
import com.ninonime.app.ui.screens.rememberFxTick
import java.util.concurrent.ConcurrentHashMap

/** Gaya nama pemilik [id]; [mine] = punya sendiri. Lihat [NameLooks.of] untuk [kind]. */
@Composable
internal fun lookOf(kind: String, id: String, mine: Boolean = false): NameLook? {
    if (mine) return NameLooks.mine
    LaunchedEffect(kind, id) { NameLooks.ask(kind, id) }
    return NameLooks.of(kind, id)
}

/**
 * Nama satu baris. Tanpa [look] sama saja dengan Text biasa. Dengan [look], huruf dan efeknya digambar di belakang tulisan yang tembus pandang, boleh keluar sedikit
 * dari tempatnya, jadi jangan dipasang di dalam elemen yang memotong tepinya. [min] = ukuran terkecil bila namanya tidak muat. [still] = tidak bergerak.
 */
@Composable
internal fun NameText(
    text: String, look: NameLook?, size: Float, color: Color, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.Bold, style: TextStyle = LocalTextStyle.current,
    lineHeight: TextUnit = TextUnit.Unspecified, letterSpacing: TextUnit = TextUnit.Unspecified, min: Float = size, still: Boolean = false,
) {
    if (look == null || text.isBlank()) {
        Text(text, modifier, color, size.sp, fontWeight = weight, letterSpacing = letterSpacing, lineHeight = lineHeight, maxLines = 1, overflow = TextOverflow.Ellipsis, style = style)
        return
    }
    var now by remember(text, look.font, size) { mutableFloatStateOf(size) }
    val laid = remember { mutableStateOf<TextLayoutResult?>(null, neverEqualPolicy()) }
    val moves = look.fx.moves && !still && !NameFonts.still()
    val tick = if (moves) rememberFxTick() else null
    val on = LocalFxOn.current
    val gear = remember { NameGear() }
    // tiap nama mulai dari saat yang berbeda, jadi tidak bergerak serempak
    val shift = remember(text) { (text.hashCode() and 63) * .31f }
    Text(
        text,
        modifier.graphicsLayer {}.drawBehind {
            val l = laid.value ?: return@drawBehind
            val beat = tick?.let { fxTick(it, on) } ?: 0
            gear.draw(this, l, look, if (tick != null && on.value) shift + beat * .04f else CALM, now)
        },
        color = Color.Transparent, fontSize = (now * look.font.scale).sp, fontFamily = NameFonts.of(look.font), fontWeight = if (look.font == NameFont.PLAIN) weight else FontWeight.Normal,
        letterSpacing = 0.sp, lineHeight = (now * 1.3f).sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
        style = style.copy(shadow = null, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)),
        onTextLayout = { laid.value = it; if (it.hasVisualOverflow && now > min) now = (now - .5f).coerceAtLeast(min) },
    )
}

/** Saat yang tenang untuk gambar diam: glitch dan petirnya sedang reda. */
private const val CALM = .9f

private fun rgb(c: Int, a: Float = 1f) = Color(0xFF000000.toInt() or c).copy(alpha = a.coerceIn(0f, 1f))
private val lights = ConcurrentHashMap<Int, Brush>()
private val petal = Path().apply { moveTo(0f, .5f); cubicTo(-.55f, .2f, -.45f, -.4f, -.12f, -.5f); lineTo(0f, -.36f); lineTo(.12f, -.5f); cubicTo(.45f, -.4f, .55f, .2f, 0f, .5f); close() }
private val spark = Path().apply { moveTo(0f, -1f); quadraticTo(0f, 0f, 1f, 0f); quadraticTo(0f, 0f, 0f, 1f); quadraticTo(0f, 0f, -1f, 0f); quadraticTo(0f, 0f, 0f, -1f); close() }

/** Yang disiapkan sekali untuk satu susunan huruf, lalu dipakai di setiap gambarnya. */
private class NameGear {
    private var of: TextLayoutResult? = null
    private var box = NameBox(0f, 1f, FloatArray(0), "")
    private var parts = emptyList<String>()
    private var letters: List<TextLayoutResult>? = null
    private var glyphs = HashMap<Char, TextLayoutResult>()

    fun draw(d: DrawScope, l: TextLayoutResult, look: NameLook, t: Float, sp: Float) {
        if (of !== l) { of = l; letters = null; glyphs = HashMap(); measure(l, with(d) { l.layoutInput.style.fontSize.toPx() }) }
        if (box.w <= 0f) return
        d.translate(l.getLineLeft(0), l.firstBaseline) { NameFxArt.draw(look, TextPen(this, l, box, ::letter, ::glyph), box, t, if (sp < 18f) .45f else 1f) }
    }

    private fun measure(l: TextLayoutResult, s: Float) {
        val text = l.layoutInput.text.text; val left = l.getLineLeft(0); val end = l.getLineEnd(0, true).coerceIn(0, text.length)
        // tanda "…" tidak selalu dihitung sebagai bagian barisnya
        val wide = (if (l.hasVisualOverflow) maxOf(l.getLineRight(0), l.size.width.toFloat()) else l.getLineRight(0)) - left
        val spans = ArrayList<Float>(); val list = ArrayList<String>(); var x = 0f; var plain = true
        for (i in 0 until end) {
            val r = l.getBoundingBox(i); val a = r.left - left; val b = r.right - left
            // huruf yang terpotong tidak punya tempat lagi di barisnya
            if (l.hasVisualOverflow && i > 0 && !joins(text, i) && (b - a < .5f || a > x + 1.5f)) break
            // emoji dan huruf gabungan memakai beberapa karakter untuk satu gambar
            if (list.isNotEmpty() && (joins(text, i) || b - x < .5f && b >= x - 1f)) { list[list.size - 1] += text[i].toString(); if (b > x) { spans[spans.size - 1] = b; x = b } } else { if (a < x - 1.5f) plain = false; spans += a; spans += b; list += text[i].toString(); x = b }
        }
        if (wide - x > 1f) { spans += x; spans += wide; list += "…" }
        // tulisan dari kanan ke kiri atau yang hurufnya saling menyambung digambar utuh
        if (!plain || list.isEmpty()) { spans.clear(); spans += 0f; spans += wide; list.clear(); list += text }
        parts = list; box = NameBox(wide, s, spans.toFloatArray(), list.joinToString("") { it.take(1) })
    }

    /** Karakter ke-[i] bagian dari gambar yang sama dengan sebelumnya. */
    private fun joins(text: String, i: Int): Boolean {
        val c = text[i]
        return c.isLowSurrogate() || c == '\u200D' || c == '\uFE0F' || text[i - 1] == '\u200D' || (c == '\uD83C' && text.getOrNull(i + 1) in '\uDFFB'..'\uDFFF') || Character.getType(c) == Character.NON_SPACING_MARK.toInt()
    }

    private fun measurer(l: TextLayoutResult) = TextMeasurer(l.layoutInput.fontFamilyResolver, l.layoutInput.density, l.layoutInput.layoutDirection, 0)
    private fun letter(i: Int): TextLayoutResult? {
        val l = of ?: return null
        val all = letters ?: measurer(l).let { m -> parts.map { m.measure(it, l.layoutInput.style, softWrap = false, maxLines = 1) } }.also { letters = it }
        return all.getOrNull(i)
    }
    private fun glyph(c: Char, size: Float): TextLayoutResult? {
        val l = of ?: return null
        return glyphs.getOrPut(c) { measurer(l).measure(c.toString(), TextStyle(fontSize = with(l.layoutInput.density) { size.toSp() }, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)) }
    }
}

/** Menggambar [NameFxArt] memakai susunan huruf yang sudah jadi. */
private class TextPen(private val d: DrawScope, main: TextLayoutResult, private val b: NameBox, private val letter: (Int) -> TextLayoutResult?, private val glyph: (Char, Float) -> TextLayoutResult?) : NamePen {
    private var now = main
    private var at = Offset(-main.getLineLeft(0), -main.firstBaseline)
    private val room = Rect(-b.s * .35f, -b.s * 1.3f, b.w + b.s * .35f, b.s * .65f)

    private fun put(c: Color, to: Offset = at, shadow: Shadow = Shadow.None, style: DrawStyle = Fill) =
        d.drawText(now, c, to, shadow = shadow, textDecoration = TextDecoration.None, drawStyle = style)
    private fun brush(stops: List<NamePen.Stop>, x0: Float, y0: Float, x1: Float, y1: Float) =
        Brush.linearGradient(*Array(stops.size) { stops[it].at to rgb(stops[it].color, stops[it].a) }, start = Offset(x0, y0), end = Offset(x1, y1))

    override fun text(color: Int, a: Float, dx: Float, dy: Float) = put(rgb(color, a), at + Offset(dx, dy))
    // tanpa alpha yang disebut, gradiennya ikut tembus pandang seperti tulisannya
    override fun paint(stops: List<NamePen.Stop>, x0: Float, y0: Float, x1: Float, y1: Float) =
        d.drawText(now, brush(stops, x0 - at.x, y0 - at.y, x1 - at.x, y1 - at.y), at, 1f, Shadow.None, textDecoration = TextDecoration.None, drawStyle = Fill)
    // hurufnya nyaris tembus pandang, jadi yang terlihat hanya cahayanya
    override fun halo(color: Int, r: Float, a: Float) = put(rgb(color, .012f), shadow = Shadow(rgb(color, a.coerceAtMost(.99f)), Offset.Zero, r * .87f))
    override fun edge(color: Int, width: Float, a: Float) = put(rgb(color, a), style = Stroke(width, join = StrokeJoin.Round))
    override fun inside(draw: () -> Unit) {
        val c = d.drawContext.canvas
        c.saveLayer(room, Paint()); draw()
        c.saveLayer(room, Paint().apply { blendMode = BlendMode.DstIn }); put(Color.Black); c.restore()
        c.restore()
    }
    override fun band(y0: Float, y1: Float, draw: () -> Unit) = d.clipRect(-b.s * 3f, y0, b.w + b.s * 3f, y1) { draw() }
    override fun letter(i: Int, dy: Float, draw: () -> Unit) {
        val one = letter.invoke(i) ?: return; val all = now; val home = at
        now = one; at = Offset(b.spans[i * 2] - one.getLineLeft(0), -one.firstBaseline)
        d.translate(0f, dy) { draw() }
        now = all; at = home
    }
    override fun sheet(stops: List<NamePen.Stop>, x0: Float, y0: Float, x1: Float, y1: Float) = d.drawRect(brush(stops, x0, y0, x1, y1), room.topLeft, room.size)
    override fun glow(x: Float, y: Float, r: Float, color: Int, a: Float, tall: Float, add: Boolean) {
        if (r <= 0f) return
        val light = lights.getOrPut(color) { Brush.radialGradient(listOf(rgb(color), rgb(color, 0f)), Offset.Zero, 1f) }
        d.withTransform({ translate(x, y); scale(r, r * tall, Offset.Zero) }) { drawCircle(light, 1f, Offset.Zero, a.coerceIn(0f, 1f), blendMode = if (add) BlendMode.Plus else BlendMode.SrcOver) }
    }
    override fun dot(x: Float, y: Float, r: Float, color: Int, a: Float) { if (r > 0f) d.drawCircle(rgb(color, a), r, Offset(x, y)) }
    override fun ring(x: Float, y: Float, r: Float, width: Float, color: Int, a: Float) { if (r > 0f) d.drawCircle(rgb(color, a), r, Offset(x, y), style = Stroke(width)) }
    override fun rect(x: Float, y: Float, w: Float, h: Float, color: Int, a: Float) = d.drawRect(rgb(color, a), Offset(x, y), Size(w, h))
    private fun lines(p: FloatArray) = Path().apply { moveTo(p[0], p[1]); for (i in 2 until p.size - 1 step 2) lineTo(p[i], p[i + 1]) }
    override fun path(p: FloatArray, width: Float, color: Int, a: Float) = d.drawPath(lines(p), rgb(color, a), style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    override fun fill(p: FloatArray, color: Int, a: Float) = d.drawPath(lines(p).apply { close() }, rgb(color, a))
    override fun star(x: Float, y: Float, r: Float, color: Int, a: Float) { if (r > 0f) d.withTransform({ translate(x, y); scale(r, r, Offset.Zero) }) { drawPath(spark, rgb(color, a)) } }
    override fun petal(x: Float, y: Float, size: Float, squash: Float, turn: Float, color: Int, a: Float) =
        d.withTransform({ translate(x, y); rotate(turn, Offset.Zero); scale(size, size * squash, Offset.Zero) }) { drawPath(petal, rgb(color, a)) }
    override fun glyph(c: Char, x: Float, y: Float, size: Float, color: Int, a: Float) { val g = glyph.invoke(c, size) ?: return; d.drawText(g, rgb(color, a), Offset(x, y - g.firstBaseline)) }
}
