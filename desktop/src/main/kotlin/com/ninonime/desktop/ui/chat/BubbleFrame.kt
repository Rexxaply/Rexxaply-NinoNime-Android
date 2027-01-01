package com.ninonime.desktop.ui.chat

import com.ninonime.app.ui.common.featBubble
import com.ninonime.app.data.BubbleFeat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ninonime.app.ui.screens.SovTheme
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.images.rememberShared
import kotlin.math.roundToInt

private const val SCALE = .36f
/** Berkas lapisan [layer] (f = bingkai, o = ornamen, x = partikel) untuk tema [i]; urutannya sama dengan Sov di HP. */
internal fun bubbleFile(layer: Char, i: Int) = "bubble/sov_c${layer}_" + (if (i < 8) "r${i + 1}" else "s%02d".format(i - 7)) + ".webp"

/**
 * Bubble bertema rank yang sama dengan ChatFrame di HP: isi gradien, partikel, bingkai yang melar mengikuti panjang pesannya, dan ornamen berukuran
 * tetap. Ornamennya boleh melewati tepi, jadi jangan dipotong. [mark] = garis sorotan (namamu disebut).
 */
@Composable
internal fun Modifier.bubble(theme: Int, mark: Color?): Modifier {
    BubbleFeat.of(theme)?.let { return featBubble(it, mark, Looks.moving) }
    val i = theme.coerceIn(0, SovTheme.COUNT - 1); val t = SovTheme.all[i]; val move = Looks.moving
    val frame = rememberShared(bubbleFile('f', i), move)
    // tiga rank pertama hanya punya bingkai
    val fx = rememberShared(if (i < 3) "" else bubbleFile('x', i), move); val orn = rememberShared(if (i < 3) "" else bubbleFile('o', i), move)
    return drawBehind {
        val r = CornerRadius(14.dp.toPx())
        drawRoundRect(Brush.verticalGradient(listOf(t.c1.copy(alpha = if (i < 3) .55f else .82f), t.dark.copy(alpha = .96f))), cornerRadius = r)
        val f = frame.value
        if (f == null) drawRoundRect(t.c2.copy(alpha = .6f), cornerRadius = r, style = Stroke(1.dp.toPx())) else { layers(f, fx, orn) }
        if (mark != null) drawRoundRect(mark, cornerRadius = r, style = Stroke(1.5.dp.toPx()))
    }
}

private fun DrawScope.layers(frame: ImageBitmap, fx: State<ImageBitmap?>, orn: State<ImageBitmap?>) = with(SovTheme) {
    val k = SCALE.dp.toPx(); val w = size.width; val h = size.height
    fx.value?.let { img ->
        // menutup seluruh bubble tanpa merusak bentuknya: diambil dari tengah plat
        val s = maxOf(w / PW, h / PH); val cw = w / s; val ch = h / s
        part(img, PX + (PW - cw) / 2, PY + (PH - ch) / 2, PX + (PW + cw) / 2, PY + (PH + ch) / 2, 0f, 0f, w, h)
    }
    val l = -PX * k; val t = -PY * k; val r = w + PX * k; val b = h + (CH_H - PY - PH) * k
    val xs = floatArrayOf(0f, CL, CH_W - CL, CH_W); val ys = floatArrayOf(0f, CT, CH_H - CB, CH_H)
    val dx = floatArrayOf(l, l + CL * k, r - CL * k, r); val dy = floatArrayOf(t, t + CT * k, b - CB * k, b)
    for (j in 0..2) for (i in 0..2) part(frame, xs[i], ys[j], xs[i + 1], ys[j + 1], dx[i], dy[j], dx[i + 1], dy[j + 1])
    orn.value?.let { img ->
        val mid = PY + PH / 2
        // permata di tengah kedua sisi, mahkota di tengah atas
        stamp(img, 0f, mid - 62, 130f, mid + 62, PX, mid, 0f, h / 2, k)
        stamp(img, PX + PW - 74, mid - 62, CH_W, mid + 62, PX + PW, mid, w, h / 2, k)
        stamp(img, CH_W / 2 - 90, 0f, CH_W / 2 + 90, PY + 40, CH_W / 2, PY, w / 2, 0f, k)
    }
}

/** Potongan gambar ditaruh sehingga titik ([ax], [ay]) jatuh di ([px], [py]). */
private fun DrawScope.stamp(img: ImageBitmap, x0: Float, y0: Float, x1: Float, y1: Float, ax: Float, ay: Float, px: Float, py: Float, k: Float) =
    part(img, x0, y0, x1, y1, px + (x0 - ax) * k, py + (y0 - ay) * k, px + (x1 - ax) * k, py + (y1 - ay) * k)

private fun DrawScope.part(img: ImageBitmap, x0: Float, y0: Float, x1: Float, y1: Float, l: Float, t: Float, r: Float, b: Float) {
    // tepinya dibulatkan bersama supaya tidak ada celah antarpotongan
    val at = IntOffset(l.roundToInt(), t.roundToInt()); val size = IntSize(r.roundToInt() - at.x, b.roundToInt() - at.y)
    if (size.width > 0 && size.height > 0) drawImage(img, IntOffset(x0.toInt(), y0.toInt()), IntSize((x1 - x0).toInt(), (y1 - y0).toInt()), at, size, filterQuality = FilterQuality.Medium)
}
