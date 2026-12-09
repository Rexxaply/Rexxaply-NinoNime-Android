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
import androidx.compose.foundation.layout.aspectRatio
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
 * lalu "Gunakan" → dipotong + dikompres di HP (≤ 8 MB, tanpa suara) dan [onDone] menerima berkasnya.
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
    // pemutar pratinjau: memutar ulang rentang terpilih
    val player = remember(uri) {
        runCatching { ExoPlayer.Builder(ctx).build().apply { setMediaItem(MediaItem.fromUri(uri)); volume = 0f; repeatMode = Player.REPEAT_MODE_OFF; prepare(); playWhenReady = true } }.getOrNull()
    }
    DisposableEffect(player) { onDispose { player?.release() } }
    LaunchedEffect(player, s, e, working) {
        val p = player ?: return@LaunchedEffect
        if (working) { p.pause(); return@LaunchedEffect }
        p.seekTo(s.toLong()); p.play()
        while (true) {
            delay(80)
            if (p.currentPosition >= e - 60 || p.playbackState == Player.STATE_ENDED) { p.seekTo(s.toLong()); p.play() }
        }
    }
    fun begin(attempt: Int, bps: Int) {
        val i = inf ?: return
        working = true; progress = 0f
        handle[0] = BannerExporter.start(ctx, uri, i, s.toLong(), e.toLong(), bps,
            onDone = { f ->
                if (f.length() > ProfileMusic.BANNER_MAX_BYTES && attempt < 2) { f.delete(); begin(attempt + 1, (bps * 0.7f).toInt().coerceAtLeast(500_000)) }
                else if (f.length() > ProfileMusic.BANNER_MAX_BYTES) { f.delete(); working = false; NnToast.show("Hasil masih di atas 8 MB. Pilih bagian yang lebih pendek.") }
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
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(BannerExporter.ASPECT).clip(RoundedCornerShape(14.dp)).background(Color.Black)) {
                if (player != null) AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { c -> PlayerView(c).apply { useController = false; resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM; this.player = player } },
                    update = { it.player = player },
                )
                if (working) Box(Modifier.fillMaxSize().background(Color(0xAA000000)), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
                        Text("Memproses ${(progress * 100).toInt()}%", color = Color.White, fontSize = 12.sp)
                    }
                }
            }
            Text("Geser kedua ujung untuk memilih bagian (maks 8 detik). Pratinjau memperlihatkan bagian yang tampil di banner.", color = Nn.Mu, fontSize = 12.sp)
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
            Row2("Durasi", "%.1f dtk".format(span / 1000f), "Perkiraan ukuran", "± %.1f MB (maks 8 MB)".format(est / 1_000_000f))
            Text("Video diperkecil di HP: dipotong sesuai bentuk banner, tanpa suara, dan dikompres tanpa menurunkan ketajaman yang terlihat.", color = Nn.Mu, fontSize = 11.sp)
            Text(
                if (working) "Memproses…" else "Gunakan", color = Color(0xFF0B1018), fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (working) Nn.S2 else Nn.Gold)
                    .clickable(enabled = !working) { begin(0, BannerExporter.targetBps(inf, span.toLong())) }.padding(vertical = 14.dp),
            )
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
