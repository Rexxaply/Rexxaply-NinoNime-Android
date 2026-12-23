package com.ninonime.desktop.ui.music

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Spectrum
import com.ninonime.desktop.music.SongPlayer
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.common.rememberImage
import kotlin.math.abs

/** Tombol bulat putar dan jeda; berputar selama lagunya dimuat. */
@Composable
internal fun PlayDot(playing: Boolean, loading: Boolean, size: Dp = 38.dp, back: Color = Nn.Gold, ink: Color = Color(0xFF0B1018), onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (src.hovered()) lerp(back, Color.White, .18f) else back)
    Box(Modifier.size(size).semantics { contentDescription = if (playing) "Jeda lagu" else "Putar lagu" }.press(src, CircleShape, onClick = onClick).background(bg), Alignment.Center) {
        if (loading) CircularProgressIndicator(Modifier.size(size * .46f), ink, 2.dp) else Ic(if (playing) "pause" else "play", size = size * .48f, tint = ink)
    }
}

/** Foto single persegi; tanpa foto memakai ikon. [fresh] = gambar yang belum tersimpan. */
@Composable
internal fun SongArt(url: String, size: Dp, back: Color = Nn.S2, ink: Color = Nn.Mu, fresh: ImageBitmap? = null) = Box(Modifier.size(size).clip(RoundedCornerShape(size * .22f)).background(back), Alignment.Center) {
    val img by rememberImage(url, size.value)
    val now = fresh ?: img
    if (now == null) Ic("note", size = size * .42f, tint = ink) else Image(now, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
}

private const val BARS = 9

/** Batang equalizer yang mengikuti suara [p]: bass di tengah, treble di tepi. Hanya menggambar selama ada suara. */
@Composable
internal fun SongBars(p: SongPlayer, on: Boolean, tint: Color, hot: Color, width: Dp = 48.dp, height: Dp = 30.dp) {
    var frame by remember { mutableLongStateOf(0L) }
    val now = remember { FloatArray(BARS) }
    LaunchedEffect(on) { if (on) while (true) withFrameNanos { frame = it } else { repeat(40) { withFrameNanos { frame = it } } } }
    Canvas(Modifier.size(width, height)) {
        frame      // dibaca di sini supaya hanya digambar ulang, bukan disusun ulang
        val bands = if (on) p.bands() else null
        val gap = 3.dp.toPx(); val w = (size.width - gap * (BARS - 1)) / BARS; val mid = (BARS - 1) / 2f
        for (i in 0 until BARS) {
            val at = abs(i - mid) / mid * (Spectrum.BANDS - 1); val lo = at.toInt(); val hi = (lo + 1).coerceAtMost(Spectrum.BANDS - 1)
            val to = bands?.let { it[lo] + (it[hi] - it[lo]) * (at - lo) } ?: 0f
            // naik cepat, turun pelan: terasa mengikuti ketukan
            now[i] += (to - now[i]) * if (to > now[i]) .85f else .20f
            val h = size.height * (.12f + .88f * now[i]).coerceIn(.12f, 1f)
            drawRoundRect(lerp(tint, hot, (now[i] * now[i]).coerceIn(0f, 1f)), Offset(i * (w + gap), (size.height - h) / 2), Size(w, h), CornerRadius(w / 2))
        }
    }
}

internal fun clock(ms: Long): String { val s = ms / 1000; return "%d:%02d".format(s / 60, s % 60) }
