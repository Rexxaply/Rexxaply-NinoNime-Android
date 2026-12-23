package com.ninonime.app.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.ColorPick

// Bagian gambar pemilih warna, dipakai HP dan NinoNime PC (bersama.txt): jangan memakai kelas Android di sini.

private fun solid(rgb: Int) = Color(0xFF000000.toInt() or rgb)

/** Bidang warna: ke kanan makin pekat, ke atas makin terang. Bisa diketuk atau digeser. */
@Composable
internal fun ColorField(c: ColorPick.Hsv, height: Dp, modifier: Modifier = Modifier, onChange: (ColorPick.Hsv) -> Unit) {
    val now by rememberUpdatedState(c)
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = "Kepekatan dan terang warna" }.glide { x, y -> onChange(now.copy(s = x, v = 1 - y)) }) {
        val r = CornerRadius(20.dp.toPx())
        drawRoundRect(Brush.horizontalGradient(listOf(Color.White, solid(ColorPick.rgb(ColorPick.Hsv(c.h, 1f, 1f))))), cornerRadius = r)
        drawRoundRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)), cornerRadius = r)
        knob(Offset(c.s * size.width, (1 - c.v) * size.height), solid(ColorPick.rgb(c)))
    }
}

/** Bilah rona. */
@Composable
internal fun HueBar(c: ColorPick.Hsv, modifier: Modifier = Modifier, onChange: (ColorPick.Hsv) -> Unit) {
    val now by rememberUpdatedState(c)
    // bidang sentuhnya lebih tinggi daripada bilahnya
    Canvas(modifier.fillMaxWidth().height(28.dp).semantics { contentDescription = "Rona warna" }.glide { x, _ -> onChange(now.copy(h = (x * 360).coerceAtMost(359.9f))) }) {
        val h = 13.dp.toPx()
        drawRoundRect(Brush.horizontalGradient(HUES), Offset(0f, (size.height - h) / 2), Size(size.width, h), CornerRadius(h / 2))
        knob(Offset(c.h / 360 * size.width, size.height / 2), solid(ColorPick.rgb(ColorPick.Hsv(c.h, 1f, 1f))))
    }
}

private val HUES = (0..6).map { solid(ColorPick.rgb(ColorPick.Hsv(it * 60f % 360, 1f, 1f))) }

/** Gambar yang warnanya bisa diambil: ketuk atau geser di atasnya. */
@Composable
internal fun ColorSampler(img: ImageBitmap, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    var at by remember(img) { mutableStateOf<Pair<Offset, Int>?>(null) }
    Box(modifier.fillMaxWidth().aspectRatio((img.width.toFloat() / img.height).coerceIn(1f, 3.2f)).semantics { contentDescription = "Ambil warna dari gambar" }.glide { x, y ->
        // gambar dipotong memenuhi kotak (Crop), jadi titiknya dihitung balik ke piksel aslinya
        val box = (img.width.toFloat() / img.height).coerceIn(1f, 3.2f); val own = img.width.toFloat() / img.height
        val px = if (own > box) .5f + (x - .5f) * box / own else x; val py = if (own < box) .5f + (y - .5f) * own / box else y
        val one = IntArray(1)
        img.readPixels(one, (px * (img.width - 1)).toInt(), (py * (img.height - 1)).toInt(), 1, 1)
        at = Offset(x, y) to (one[0] and 0xFFFFFF)
        onPick(one[0] and 0xFFFFFF)
    }) {
        Image(img, null, Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop)
        at?.let { (p, rgb) -> Canvas(Modifier.fillMaxSize()) { knob(Offset(p.x * size.width, p.y * size.height), solid(rgb), 14.dp) } }
    }
}

/** Penunjuk bulat: isi warnanya, cincin putih, dan garis gelap tipis supaya terlihat di warna terang. */
private fun DrawScope.knob(at: Offset, fill: Color, radius: Dp = 10.dp) {
    val r = radius.toPx(); val ring = 3.dp.toPx()
    drawCircle(Color.Black.copy(alpha = .28f), r + 1.dp.toPx(), at)
    drawCircle(Color.White, r, at)
    drawCircle(fill, r - ring, at)
    drawCircle(Color.Black.copy(alpha = .14f), r - ring, at, style = Stroke(1.dp.toPx()))
}

/** Melaporkan posisi jari atau kursor 0..1 sejak ditekan sampai dilepas; halaman di belakangnya tidak ikut bergulir. */
@Composable
private fun Modifier.glide(onMove: (Float, Float) -> Unit): Modifier {
    val move by rememberUpdatedState(onMove)
    return pointerInput(Unit) {
        fun send(p: Offset) = move((p.x / size.width).coerceIn(0f, 1f), (p.y / size.height).coerceIn(0f, 1f))
        awaitEachGesture {
            val down = awaitFirstDown(); down.consume(); send(down.position)
            while (true) {
                val p = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!p.pressed) break
                p.consume(); send(p.position)
            }
        }
    }
}

private val Pipette: ImageVector by lazy {
    ImageVector.Builder("pipette", 24.dp, 24.dp, 24f, 24f)
        .addPath(PathParser().parsePathString("M2.8 21.2l.8-3.600L12.600 8.600l2.800 2.800-9 9zM11 7l6 6M14 10l4.300-4.300").toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(PathParser().parsePathString("M12.600 7.200l3-3a2.950 2.950 0 0 1 4.200 4.200l-3 3z").toNodes(), fill = SolidColor(Color.Black)).build()
}

@Composable
internal fun PipetteIcon(tint: Color, size: Dp = 18.dp) = Icon(Pipette, null, Modifier.size(size), tint)
