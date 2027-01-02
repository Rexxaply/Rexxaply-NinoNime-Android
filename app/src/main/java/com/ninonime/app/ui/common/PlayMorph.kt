package com.ninonime.app.ui.common

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.ninonime.app.ui.player.PlayShapes
import kotlin.math.cos
import kotlin.math.sin

/** Keadaan tombol putar: [PAUSED] bergambar putar, [PLAYING] bergambar jeda. */
internal enum class PlayLook { PAUSED, PLAYING, LOADING }
internal fun playLook(playing: Boolean, loading: Boolean = false) = if (loading) PlayLook.LOADING else if (playing) PlayLook.PLAYING else PlayLook.PAUSED

private const val MORPH_MS = 420

/** Bentuk yang sedang tampil. Digambar ulang lewat [tick] saja, dan berhenti menggambar begitu bentuknya sudah diam. */
private class PlayMorph(first: PlayLook) {
    var tick by mutableIntStateOf(0)
    val now = FloatArray(PlayShapes.SIZE); var angle = 0f
    val path = Path()
    private val from = FloatArray(PlayShapes.SIZE); private val to = FloatArray(PlayShapes.SIZE)
    private var shown: PlayLook? = null
    init { aim(first, 0L); to.copyInto(now); if (first != PlayLook.LOADING) shown = first }

    private fun aim(look: PlayLook, ms: Long) { when (look) { PlayLook.PLAYING -> PlayShapes.pause.copyInto(to); PlayLook.PAUSED -> PlayShapes.play.copyInto(to); PlayLook.LOADING -> PlayShapes.loader(ms, to) } }

    suspend fun run(look: PlayLook) {
        if (look == shown) return
        now.copyInto(from); val a0 = angle; val end = PlayShapes.rest(a0, half = look == PlayLook.PLAYING)
        shown = null
        var start = -1L
        while (true) {
            val ms = withFrameMillis { t -> if (start < 0) start = t; t - start }
            val f = PlayShapes.smooth(ms / MORPH_MS.toFloat())
            aim(look, ms)
            for (i in now.indices) now[i] = PlayShapes.mix(from[i], to[i], f)
            angle = if (look == PlayLook.LOADING) a0 + PlayShapes.spin(ms) else PlayShapes.mix(a0, end, f)
            tick++
            if (look != PlayLook.LOADING && ms >= MORPH_MS) { angle = 0f; shown = look; return }
        }
    }

    fun trace(half: Float, cx: Float, cy: Float) {
        path.rewind()
        val rad = Math.toRadians(angle.toDouble()); val c = cos(rad).toFloat() * half; val s = sin(rad).toFloat() * half
        for (side in 0..1) {
            val o = side * PlayShapes.HALF * 2
            for (i in 0 until PlayShapes.HALF) {
                val x = now[o + i * 2]; val y = now[o + i * 2 + 1]; val px = cx + x * c - y * s; val py = cy + x * s + y * c
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
        }
    }
}

/** Gambar putar, jeda, dan memuat yang saling berubah bentuk. */
@Composable
internal fun PlayGlyph(look: PlayLook, size: Dp, color: Color, modifier: Modifier = Modifier) {
    val m = remember { PlayMorph(look) }
    LaunchedEffect(look) { m.run(look) }
    val label = when (look) { PlayLook.PLAYING -> "Jeda"; PlayLook.PAUSED -> "Putar"; PlayLook.LOADING -> "Memuat" }
    Canvas(modifier.size(size).semantics { contentDescription = label }) {
        m.tick; m.trace(this.size.minDimension / 2f, center.x, center.y); drawPath(m.path, color)
    }
}

/** Bentuk memuat saja, untuk tempat yang tidak punya tombol putar. */
@Composable
internal fun MorphLoader(size: Dp, color: Color, modifier: Modifier = Modifier) = PlayGlyph(PlayLook.LOADING, size, color, modifier)

/** Tombol putar: bulat saat berhenti dan memuat, kotak membulat saat berjalan. */
@Composable
internal fun PlayButton(look: PlayLook, size: Dp, back: Color, ink: Color, modifier: Modifier = Modifier, glyph: Float = .46f, onClick: () -> Unit) {
    val round by animateFloatAsState(if (look == PlayLook.PLAYING) .34f else .5f, tween(MORPH_MS, easing = FastOutSlowInEasing), label = "sudutPutar")
    Box(modifier.size(size).graphicsLayer { clip = true; shape = RoundedCornerShape((round * 100).toInt()) }.background(back).clickable(onClick = onClick), Alignment.Center) {
        PlayGlyph(look, size * glyph, ink)
    }
}
