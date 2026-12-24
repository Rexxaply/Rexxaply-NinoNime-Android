package com.ninonime.desktop.ui.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.ThemeSong
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.music.SongDeck
import com.ninonime.desktop.music.key
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.SoftBackdrop
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.music.PlayDot
import com.ninonime.desktop.ui.music.SongArt
import com.ninonime.desktop.ui.music.clock
import kotlin.math.sin

/** Pemutar besar: lagu yang sedang diputar, atau lagu pertama selama belum ada yang dipilih. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SongPanel(all: List<ThemeSong>, cover: String, deck: SongDeck) {
    val m = LocalMetrics.current
    val at = all.indexOfFirst { it.key == deck.key }
    val t = all[at.coerceAtLeast(0)]
    val on = at >= 0
    val small = m.content < 620f
    val art = rememberMeta(t, deck)?.cover?.ifEmpty { null } ?: cover
    val shape = RoundedCornerShape((m.radius * 1.3f).dp)
    Box(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp).clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape)) {
        SoftBackdrop(art, Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(Nn.S1.copy(alpha = .82f)))
        Row(Modifier.fillMaxWidth().padding(if (small) 16.dp else 22.dp), Arrangement.spacedBy(if (small) 16.dp else 24.dp), if (small) Alignment.Top else Alignment.CenterVertically) {
            SongArt(art, if (small) 84.dp else 176.dp)
            Column(Modifier.weight(1f), Arrangement.spacedBy(if (small) 8.dp else 10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(songUse(t), fontSize = m.small.sp, fontWeight = FontWeight.Bold, color = Nn.RedT, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t.title.ifEmpty { "Tanpa judul" }, fontSize = (m.h2 * 1.05f).sp, lineHeight = (m.h2 * 1.3f).sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (t.artist.isNotEmpty()) Text(t.artist, fontSize = m.text.sp, color = Nn.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Times(on, deck)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.height(48.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                        if (all.size > 1) IconBtn("back", "Lagu sebelumnya", enabled = at > 0) { deck.press(all[at - 1]) }
                        PlayDot(on && deck.playing, on && deck.loading, 48.dp, Nn.Red, Color.White) { deck.press(t) }
                        if (all.size > 1) IconBtn("chev", "Lagu berikutnya", enabled = at in 0 until all.lastIndex) { deck.press(all[at + 1]) }
                    }
                    Row(Modifier.height(48.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        Ic("volume", size = 19.dp, tint = Nn.Soft)
                        Line(deck.volume / 100f, true, "Volume lagu", Modifier.width(110.dp), { deck.loud((it * 100).toInt()) })
                    }
                    GhostButton("Buka di YouTube", icon = "browser") { deck.youtube(t) }
                }
            }
            if (!small && m.content >= 900f) LevelBars(deck, 13, 96.dp, 92.dp, on && deck.playing)
        }
    }
}

/** Garis waktu yang bisa digeser. Posisinya dibaca di sini saja, jadi panel lainnya tidak disusun ulang tiap detik. */
@Composable
private fun Times(on: Boolean, deck: SongDeck) {
    val m = LocalMetrics.current
    var drag by remember { mutableFloatStateOf(-1f) }
    val dur = if (on) deck.durMs else 0L
    val pos = if (!on) 0L else if (drag >= 0f) (drag * dur).toLong() else deck.posMs
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Line(if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f, dur > 0, "Posisi lagu", Modifier.fillMaxWidth(), { drag = it }) { if (drag >= 0f) deck.seek((drag * dur).toLong()); drag = -1f }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(if (on && deck.loading) "Memuat audio…" else if (on) deck.note else "", fontSize = (m.small - 1).sp, color = Nn.Soft)
            Text(if (dur > 0) "${clock(pos)} / ${clock(dur)}" else "", fontSize = (m.small - 1).sp, color = Nn.Soft)
        }
    }
}

/** Garis tipis yang bisa diklik dan digeser; pegangannya tampil saat didekati kursor. */
@Composable
private fun Line(at: Float, enabled: Boolean, name: String, modifier: Modifier, onMove: (Float) -> Unit, onDone: () -> Unit = {}) {
    val src = remember { MutableInteractionSource() }
    val near = src.hovered()
    val move by rememberUpdatedState(onMove); val done by rememberUpdatedState(onDone)
    Canvas(
        modifier.height(22.dp).hoverable(src).semantics { contentDescription = name }
            .pointerInput(enabled) { if (enabled) detectTapGestures { o -> move((o.x / size.width).coerceIn(0f, 1f)); done() } }
            .pointerInput(enabled) {
                if (enabled) detectHorizontalDragGestures(onDragStart = { o -> move((o.x / size.width).coerceIn(0f, 1f)) }, onDragEnd = { done() }, onDragCancel = { done() }) { c, _ -> c.consume(); move((c.position.x / size.width).coerceIn(0f, 1f)) }
            },
    ) {
        val h = 4.dp.toPx(); val y = (size.height - h) / 2; val r = CornerRadius(h / 2)
        drawRoundRect(Color.White.copy(alpha = .18f), Offset(0f, y), Size(size.width, h), r)
        if (at > 0f) drawRoundRect(Nn.Red, Offset(0f, y), Size(size.width * at, h), r)
        if (enabled && near) drawCircle(Color.White, 6.dp.toPx(), Offset((size.width * at).coerceIn(6.dp.toPx(), size.width - 6.dp.toPx()), size.height / 2))
    }
}

/** Batang yang naik turun menurut keras lagunya; hanya digambar ulang selama ada suara. */
@Composable
internal fun LevelBars(deck: SongDeck, count: Int, width: Dp, height: Dp, on: Boolean = true) {
    var frame by remember { mutableLongStateOf(0L) }
    val now = remember { FloatArray(count) }
    LaunchedEffect(on) { if (on) while (true) withFrameNanos { frame = it } else repeat(40) { withFrameNanos { frame = it } } }
    Canvas(Modifier.size(width, height)) {
        val s = frame / 1e9
        val loud = if (on) deck.level else 0f
        val gap = 3.dp.toPx(); val w = (size.width - gap * (count - 1)) / count; val mid = (count - 1) / 2f
        for (i in 0 until count) {
            val far = if (mid > 0) kotlin.math.abs(i - mid) / mid else 0f
            val to = loud * (1f - .45f * far) * (.72f + .28f * sin(s * (5.1 + i % 4 * 1.7) + i * 1.9).toFloat())
            now[i] += (to - now[i]) * if (to > now[i]) .5f else .14f
            val h = size.height * (.08f + .92f * now[i]).coerceIn(.08f, 1f)
            drawRoundRect(lerp(Nn.RedT.copy(alpha = .55f), Nn.RedT, now[i].coerceIn(0f, 1f)), Offset(i * (w + gap), (size.height - h) / 2), Size(w, h), CornerRadius(w / 2))
        }
    }
}
