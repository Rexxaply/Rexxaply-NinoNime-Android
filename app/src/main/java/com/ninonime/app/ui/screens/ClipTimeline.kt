package com.ninonime.app.ui.screens

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.clip.ClipExporter
import com.ninonime.app.data.clip.ClipMath
import com.ninonime.app.data.clip.ClipSource
import com.ninonime.app.ui.player.fmtTime
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val THUMBS = 10

/**
 * Timeline trimmer gaya editor video dalam satu batang: strip thumbnail jendela [wStart]..[wStart]+[win], pegangan kiri/kanan
 * (awal & akhir potongan), dan playhead putih. Semua bisa diseret; pratinjau ikut di-seek real-time lewat [ctl] (live scrubbing).
 * Di bawahnya bilah tipis: buffer pratinjau (putih transparan) dan progres di dalam klip (merah).
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun ClipTimeline(
    src: ClipSource, dur: Long, s: Long, e: Long, wStart: Long, win: Long, enabled: Boolean, ctl: PreviewCtl, paused: Boolean,
    onRange: (Long, Long) -> Unit,
) {
    val thumbs = remember(src.url) { mutableStateMapOf<Int, ImageBitmap>() }
    var noThumbs by remember(src.url) { mutableStateOf(false) }
    ThumbLoader(src, wStart, win, thumbs) { noThumbs = true }

    val sS by rememberUpdatedState(s); val eS by rememberUpdatedState(e)
    val pausedS by rememberUpdatedState(paused); val onRangeS by rememberUpdatedState(onRange)
    val head = ClipMath.clampHead(ctl.posMs, s, e)
    val density = LocalDensity.current
    val slop = with(density) { 22.dp.toPx() }
    val handleW = with(density) { 12.dp.toPx() }

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp)) {
            Text("Potong (${fmtTime(wStart)} - ${fmtTime(wStart + win)})", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Mu, modifier = Modifier.weight(1f))
            Text(
                ClipMath.relLabel(head, s, e), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Nn.Tx,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        Box(
            Modifier.fillMaxWidth().height(58.dp)
                .pointerInput(enabled, wStart, win, dur) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { o ->
                        val ms = ClipMath.clampHead(ClipMath.xToMs(o.x, size.width.toFloat(), wStart, win), sS, eS)
                        ctl.beginScrub(); ctl.seek(ms); ctl.endScrub(ms, pausedS)
                    }
                }
                .pointerInput(enabled, wStart, win, dur) {
                    if (!enabled) return@pointerInput
                    var target = ClipMath.Target.PLAYHEAD
                    fun apply(x: Float) {
                        val ms = ClipMath.xToMs(x, size.width.toFloat(), wStart, win)
                        when (target) {
                            ClipMath.Target.START -> {
                                val a = ClipMath.clampStart(ms, eS, ClipExporter.MIN_MS, ClipExporter.MAX_MS)
                                onRangeS(a, eS); ctl.seek(a)
                            }
                            ClipMath.Target.END -> {
                                val b = ClipMath.clampEnd(ms, sS, dur, ClipExporter.MIN_MS, ClipExporter.MAX_MS)
                                onRangeS(sS, b); ctl.seek(b)
                            }
                            ClipMath.Target.PLAYHEAD -> ctl.seek(ClipMath.clampHead(ms, sS, eS))
                        }
                    }
                    fun finish() {
                        val at = when (target) {
                            ClipMath.Target.START -> sS
                            ClipMath.Target.END -> (eS - 1_500).coerceAtLeast(sS)      // putar ulang detik-detik terakhir supaya ujung potongan terlihat
                            ClipMath.Target.PLAYHEAD -> ClipMath.clampHead(ctl.posMs, sS, eS)
                        }
                        ctl.endScrub(at, pausedS)
                    }
                    detectDragGestures(
                        onDragStart = { o ->
                            val w = size.width.toFloat()
                            target = ClipMath.pick(
                                o.x, ClipMath.msToFrac(sS, wStart, win) * w, ClipMath.msToFrac(eS, wStart, win) * w,
                                ClipMath.msToFrac(ClipMath.clampHead(ctl.posMs, sS, eS), wStart, win) * w, slop,
                            )
                            ctl.beginScrub(); apply(o.x)
                        },
                        onDragEnd = { finish() },
                        onDragCancel = { finish() },
                        onDrag = { ch, _ -> ch.consume(); apply(ch.position.x) },
                    )
                },
        ) {
            // strip thumbnail (placeholder rapi bila sumber tidak bisa diekstrak, mis. HLS)
            Row(Modifier.fillMaxSize().padding(vertical = 5.dp, horizontal = 6.dp).clip(RoundedCornerShape(8.dp)).background(Nn.S2)) {
                for (i in 0 until THUMBS) {
                    Box(Modifier.weight(1f).fillMaxHeight().background(if (i % 2 == 0) Nn.S1 else Nn.S2)) {
                        if (!noThumbs) thumbs[i]?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                    }
                }
            }
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height
                val xs = ClipMath.msToFrac(s, wStart, win) * w
                val xe = ClipMath.msToFrac(e, wStart, win) * w
                val xh = ClipMath.msToFrac(head, wStart, win) * w
                val dim = Color.Black.copy(alpha = .58f)
                // di luar potongan diredupkan
                if (xs > 0f) drawRect(dim, Offset(0f, 5.dp.toPx()), Size(xs, h - 10.dp.toPx()))
                if (xe < w) drawRect(dim, Offset(xe, 5.dp.toPx()), Size(w - xe, h - 10.dp.toPx()))
                // bingkai potongan: garis atas & bawah merah
                val bw = 2.5.dp.toPx()
                drawRect(Nn.Red, Offset(xs, 0f), Size((xe - xs).coerceAtLeast(0f), bw))
                drawRect(Nn.Red, Offset(xs, h - bw), Size((xe - xs).coerceAtLeast(0f), bw))
                // pegangan kiri & kanan dengan garis pegangan putih
                val r = CornerRadius(4.dp.toPx())
                drawRoundRect(Nn.Red, Offset(xs - handleW, 0f), Size(handleW, h), r)
                drawRoundRect(Nn.Red, Offset(xe, 0f), Size(handleW, h), r)
                val gh = h * .34f
                drawLine(Color.White, Offset(xs - handleW / 2, h / 2 - gh / 2), Offset(xs - handleW / 2, h / 2 + gh / 2), 2.dp.toPx())
                drawLine(Color.White, Offset(xe + handleW / 2, h / 2 - gh / 2), Offset(xe + handleW / 2, h / 2 + gh / 2), 2.dp.toPx())
                // playhead vertikal
                drawRect(Color.White, Offset(xh - 1.dp.toPx(), 0f), Size(2.dp.toPx(), h))
                drawCircle(Color.White, 4.5.dp.toPx(), Offset(xh, 2.dp.toPx()))
            }
        }
        // bilah buffer pratinjau (putih transparan) + progres di dalam klip (merah), skala sama dengan strip di atas
        Canvas(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp).height(3.dp)) {
            val w = size.width; val h = size.height
            drawRoundRect(Color.White.copy(alpha = .12f), size = Size(w, h), cornerRadius = CornerRadius(h / 2))
            val xh = ClipMath.msToFrac(head, wStart, win) * w
            val xb = ClipMath.msToFrac(ctl.bufMs.coerceAtLeast(head), wStart, win) * w
            if (xb > xh) drawRect(Color.White.copy(alpha = .45f), Offset(xh, 0f), Size(xb - xh, h))
            val xs = ClipMath.msToFrac(s, wStart, win) * w
            if (xh > xs) drawRect(Nn.Red, Offset(xs, 0f), Size(xh - xs, h))
        }
    }
}

/**
 * Ambil [THUMBS] frame jendela timeline secara asinkron (IO), satu per satu, tampil bertahap. HLS dan sumber yang gagal
 * diekstrak → [onUnsupported] (placeholder). Cookie tidak dikirim ke pengekstrak (ia bisa mengikuti alihan ke host lain).
 */
@Composable
private fun ThumbLoader(src: ClipSource, wStart: Long, win: Long, out: MutableMap<Int, ImageBitmap>, onUnsupported: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val unsupported by rememberUpdatedState(onUnsupported)
    LaunchedEffect(src.url, wStart, win) {
        if (ClipMath.kindOf(src.url, src.isHls) != ClipMath.Kind.OTHER) { unsupported(); return@LaunchedEffect }
        delay(450)      // jendela sedang digeser (slider posisi): tunggu berhenti dulu
        out.clear()
        val ok = withContext(Dispatchers.IO) {
            val mmr = MediaMetadataRetriever()
            try {
                if (ClipMath.isLocal(src.url)) mmr.setDataSource(ctx, android.net.Uri.parse(src.url))
                else mmr.setDataSource(src.url, src.headers.filterKeys { !it.equals("Cookie", true) })
                var got = 0
                for (i in 0 until THUMBS) {
                    ensureActive()
                    val us = (wStart + win * (2 * i + 1) / (2L * THUMBS)) * 1000L
                    val bmp: Bitmap? = runCatching {
                        if (Build.VERSION.SDK_INT >= 27) mmr.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 160, 90)
                        else mmr.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { Bitmap.createScaledBitmap(it, 160, 90, true) }
                    }.getOrNull()
                    if (bmp == null) { if (got == 0) return@withContext false else continue }
                    got++
                    val img = bmp.asImageBitmap()
                    withContext(Dispatchers.Main) { out[i] = img }
                }
                got > 0
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Throwable) {
                false
            } finally {
                runCatching { mmr.release() }
            }
        }
        if (!ok) unsupported()
    }
}
