package com.ninonime.app.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.ninonime.app.data.BannerExporter
import com.ninonime.app.data.BannerInfo
import com.ninonime.app.data.ProfileMusic
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Pangkas banner video: pilih rentang (maks 8 detik), lihat pratinjau sebesar tampilan banner, lihat perkiraan ukuran,
 * lalu "Gunakan" → dipotong + dikompres di HP (≤ 15 MB, tanpa suara) dan [onDone] menerima berkasnya.
 */
@OptIn(ExperimentalMaterial3Api::class, UnstableApi::class)
@Composable
fun BannerTrimScreen(uri: Uri, onBack: () -> Unit, onDone: (File) -> Unit) {
    val ctx = LocalContext.current
    var info by remember { mutableStateOf<BannerInfo?>(null) }
    var failed by remember { mutableStateOf<String?>(null) }
    var s by remember { mutableFloatStateOf(0f) }
    var e by remember { mutableFloatStateOf(0f) }
    var working by remember { mutableStateOf(false) }
    var pos by remember { mutableFloatStateOf(0f) }
    var paused by remember { mutableStateOf(false) }
    var panX by remember { mutableFloatStateOf(.5f) }
    var panY by remember { mutableFloatStateOf(.5f) }
    var thumbs by remember { mutableStateOf<List<androidx.compose.ui.graphics.ImageBitmap>>(emptyList()) }
    var progress by remember { mutableFloatStateOf(0f) }
    val handle = remember { arrayOfNulls<BannerExporter.Handle>(1) }
    BackHandler { handle[0]?.cancel(); onBack() }
    DisposableEffect(Unit) { onDispose { handle[0]?.cancel() } }
    LaunchedEffect(uri) {
        try {
            val i = withContext(Dispatchers.IO) { BannerExporter.probe(ctx, uri) }
            info = i; s = 0f; e = minOf(i.durMs, BannerExporter.MAX_MS).toFloat()
        } catch (x: kotlinx.coroutines.CancellationException) { throw x }
        catch (x: Exception) { failed = x.message ?: "Video tidak bisa dibaca." }
    }
    val inf = info
    // jejeran gambar kecil sepanjang video (untuk melihat posisi potongan)
    LaunchedEffect(inf) {
        val i = inf ?: return@LaunchedEffect
        thumbs = withContext(Dispatchers.IO) {
            val r = android.media.MediaMetadataRetriever()
            try {
                r.setDataSource(ctx, uri)
                (0 until 10).mapNotNull { k ->
                    r.getFrameAtTime((i.durMs * (k + .5f) / 10f * 1000f).toLong(), android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?.let { b -> android.graphics.Bitmap.createScaledBitmap(b, 120, (120f * b.height / b.width).toInt().coerceAtLeast(1), true).asImageBitmap() }
                }
            } catch (x: Exception) { emptyList() } finally { runCatching { r.release() } }
        }
    }
    // pemutar pratinjau: memutar ulang rentang terpilih
    val player = remember(uri) {
        runCatching { ExoPlayer.Builder(ctx).build().apply { setMediaItem(MediaItem.fromUri(uri)); volume = 0f; repeatMode = Player.REPEAT_MODE_OFF; prepare(); playWhenReady = true } }.getOrNull()
    }
    DisposableEffect(player) { onDispose { player?.release() } }
    LaunchedEffect(player, s, e, working, paused) {
        val p = player ?: return@LaunchedEffect
        if (working) { p.pause(); return@LaunchedEffect }
        if (paused) { p.pause(); return@LaunchedEffect }
        if (p.currentPosition < s || p.currentPosition >= e - 60) p.seekTo(s.toLong())
        p.play()
        while (true) {
            delay(80)
            pos = p.currentPosition.toFloat()
            if (p.currentPosition >= e - 60 || p.playbackState == Player.STATE_ENDED) { p.seekTo(s.toLong()); p.play() }
        }
    }
    fun begin(attempt: Int, bps: Int) {
        val i = inf ?: return
        working = true; progress = 0f
        handle[0] = BannerExporter.start(ctx, uri, i, s.toLong(), e.toLong(), bps, panX, panY,
            onDone = { f ->
                val len = f.length()
                if (len > ProfileMusic.BANNER_MAX_BYTES && attempt < 3) { f.delete(); begin(attempt + 1, (bps * ProfileMusic.BANNER_MAX_BYTES * 0.9f / len.coerceAtLeast(1L)).toInt().coerceAtLeast(700_000)) }
                else if (len > ProfileMusic.BANNER_MAX_BYTES) { f.delete(); working = false; NnToast.show("Hasil masih di atas 15 MB. Pilih bagian yang lebih pendek.") }
                else { working = false; onDone(f) }
            },
            onError = { m -> working = false; NnToast.show(m) })
    }
    LaunchedEffect(working) {
        while (working) { delay(250); handle[0]?.progress()?.let { if (it >= 0f) progress = it } }
    }
    PageFrameFixed("Pangkas banner", { handle[0]?.cancel(); onBack() }) {
        if (inf == null) {
            Text(failed ?: "Membaca video…", color = if (failed != null) Color(0xFFFF6B70) else Nn.Mu, fontSize = 13.sp)
            return@PageFrameFixed
        }
        val dur = inf.durMs.toFloat()
        val span = (e - s)
        val est = BannerExporter.estimateBytes(inf, span.toLong())
        val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
        val preview: @Composable (Modifier) -> Unit = { mod ->
            Box(mod.aspectRatio(BannerExporter.ASPECT).clip(RoundedCornerShape(14.dp)).background(Color.Black)) {
                if (player != null) AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { c -> PlayerView(c).apply { useController = false; resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT; setShutterBackgroundColor(android.graphics.Color.TRANSPARENT); this.player = player } },
                    update = { it.player = player },
                )
                // kotak potongan: emas = bagian yang disimpan (5:4), garis putus = kira-kira yang terlihat di HP; di luar kotak digelapkan
                androidx.compose.foundation.Canvas(
                    Modifier.fillMaxSize().pointerInput(inf) {
                        // seret untuk menggeser kotak potongan di atas video
                        detectDragGestures { change, d ->
                            change.consume()
                            val vw = inf.w.toFloat().coerceAtLeast(1f); val vh = inf.h.toFloat().coerceAtLeast(1f)
                            val sc = minOf(size.width / vw, size.height / vh)
                            val cw = minOf(vw, vh * BannerExporter.ASPECT); val ch = cw / BannerExporter.ASPECT
                            val slackX = (vw - cw) * sc; val slackY = (vh - ch) * sc
                            if (slackX > 1f) panX = (panX + d.x / slackX).coerceIn(0f, 1f)
                            if (slackY > 1f) panY = (panY + d.y / slackY).coerceIn(0f, 1f)
                        }
                    },
                ) {
                    val vw = inf.w.toFloat().coerceAtLeast(1f); val vh = inf.h.toFloat().coerceAtLeast(1f)
                    val sc = minOf(size.width / vw, size.height / vh); val dw = vw * sc; val dh = vh * sc
                    val ox = (size.width - dw) / 2; val oy = (size.height - dh) / 2
                    val cw = minOf(vw, vh * BannerExporter.ASPECT) * sc; val ch = cw / BannerExporter.ASPECT
                    val cx = ox + (dw - cw) * panX; val cy = oy + (dh - ch) * panY
                    val shade = Color(0xB3000000)
                    drawRect(shade, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Size(size.width, cy))
                    drawRect(shade, androidx.compose.ui.geometry.Offset(0f, cy + ch), androidx.compose.ui.geometry.Size(size.width, size.height - cy - ch))
                    drawRect(shade, androidx.compose.ui.geometry.Offset(0f, cy), androidx.compose.ui.geometry.Size(cx, ch))
                    drawRect(shade, androidx.compose.ui.geometry.Offset(cx + cw, cy), androidx.compose.ui.geometry.Size(size.width - cx - cw, ch))
                    drawRect(Nn.Gold, androidx.compose.ui.geometry.Offset(cx, cy), androidx.compose.ui.geometry.Size(cw, ch), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                    val pw = minOf(cw, ch * 1.06f); val ph = pw / 1.06f
                    drawRect(
                        Color.White.copy(alpha = .85f), androidx.compose.ui.geometry.Offset(cx + (cw - pw) / 2, cy + (ch - ph) / 2), androidx.compose.ui.geometry.Size(pw, ph),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                    )
                }
                // tombol jeda / putar
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(8.dp).size(38.dp).clip(CircleShape).background(Color(0x99000000)).clickable(enabled = !working) { paused = !paused },
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.foundation.Canvas(Modifier.size(16.dp)) {
                        if (paused) {
                            val path = androidx.compose.ui.graphics.Path().apply { moveTo(size.width * .15f, 0f); lineTo(size.width, size.height / 2); lineTo(size.width * .15f, size.height); close() }
                            drawPath(path, Color.White)
                        } else {
                            val bw = size.width * .3f
                            drawRect(Color.White, androidx.compose.ui.geometry.Offset(size.width * .1f, 0f), androidx.compose.ui.geometry.Size(bw, size.height))
                            drawRect(Color.White, androidx.compose.ui.geometry.Offset(size.width * .6f, 0f), androidx.compose.ui.geometry.Size(bw, size.height))
                        }
                    }
                }
                // penghitung waktu seperti klip: posisi dalam potongan / panjang potongan
                Text(
                    "${fmt((pos - s).coerceIn(0f, span))} / ${fmt(span)}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(50)).background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 4.dp),
                )
                if (working) Box(Modifier.fillMaxSize().background(Color(0xAA000000)), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
                        Text("Memproses ${(progress * 100).toInt()}%", color = Color.White, fontSize = 12.sp)
                    }
                }
            }
        }
        val controls: @Composable (Modifier) -> Unit = { mod ->
            Column(mod, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Geser kedua ujung untuk memilih bagian (maks 8 detik). Seret pratinjau untuk menggeser kotak. Kotak emas = bagian yang disimpan sebagai banner (5:4). Garis putus-putus = kira-kira yang terlihat di HP; di tablet hampir seluruh kotak emas terlihat, hanya bagian bawahnya sedikit terpotong.", color = Nn.Mu, fontSize = 12.sp)
                // jejeran frame: bagian terpilih terang, sisanya gelap; garis putih = posisi putar saat ini
                Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(10.dp)).background(Nn.S2)) {
                    androidx.compose.foundation.layout.Row(Modifier.fillMaxSize()) {
                        for (t in thumbs) androidx.compose.foundation.Image(t, null, Modifier.weight(1f).fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    }
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        val w = size.width; val x0 = w * s / dur; val x1 = w * e / dur
                        drawRect(Color(0xAA000000), androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Size(x0, size.height))
                        drawRect(Color(0xAA000000), androidx.compose.ui.geometry.Offset(x1, 0f), androidx.compose.ui.geometry.Size(w - x1, size.height))
                        drawRect(Nn.Gold, androidx.compose.ui.geometry.Offset(x0, 0f), androidx.compose.ui.geometry.Size(x1 - x0, size.height), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                        val px = (w * pos / dur).coerceIn(x0, x1)
                        drawLine(Color.White, androidx.compose.ui.geometry.Offset(px, 0f), androidx.compose.ui.geometry.Offset(px, size.height), 2.dp.toPx())
                    }
                }
                RangeSlider(
                    value = s..e, enabled = !working,
                    onValueChange = { r ->
                        var ns = r.start; var ne = r.endInclusive
                        val maxS = BannerExporter.MAX_MS.toFloat(); val minS = minOf(BannerExporter.MIN_MS.toFloat(), dur)
                        if (ne - ns > maxS) { if (ns != s) ne = ns + maxS else ns = ne - maxS }
                        if (ne - ns < minS) { if (ns != s) ns = ne - minS else ne = ns + minS }
                        s = ns.coerceIn(0f, dur); e = ne.coerceIn(0f, dur)
                    },
                    valueRange = 0f..dur,
                    colors = SliderDefaults.colors(thumbColor = Nn.Gold, activeTrackColor = Nn.Gold, inactiveTrackColor = Nn.S2),
                )
                Row2("Mulai", fmt(s), "Selesai", fmt(e))
                Row2("Durasi", "%.1f dtk".format(span / 1000f), "Perkiraan ukuran", "± %.1f MB (maks 15 MB)".format(est / 1_000_000f))
                Text("Video diperkecil di HP: dipotong sesuai bentuk banner, tanpa suara, dan dikompres tanpa menurunkan ketajaman yang terlihat.", color = Nn.Mu, fontSize = 11.sp)
                Text(
                    if (working) "Memproses…" else "Gunakan", color = Color(0xFF0B1018), fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (working) Nn.S2 else Nn.Gold)
                        .clickable(enabled = !working) { begin(0, BannerExporter.targetBps(inf, span.toLong())) }.padding(vertical = 14.dp),
                )
            }
        }
        // tablet/landscape: pratinjau di kiri (tidak melebar penuh), pengaturan di kanan
        if (wide) androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            preview(Modifier.width(380.dp))
            controls(Modifier.weight(1f))
        } else Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            preview(Modifier.fillMaxWidth())
            controls(Modifier.fillMaxWidth())
        }
    }
}

private fun fmt(ms: Float): String { val t = (ms / 1000f); return "%d:%04.1f".format((t / 60).toInt(), t % 60) }

@Composable
private fun Row2(a: String, av: String, b: String, bv: String) {
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Column { Text(a, color = Nn.Mu, fontSize = 11.sp); Text(av, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
        Column(horizontalAlignment = Alignment.End) { Text(b, color = Nn.Mu, fontSize = 11.sp); Text(bv, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
    }
}
