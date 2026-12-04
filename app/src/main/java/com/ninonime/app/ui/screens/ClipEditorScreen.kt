package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.ninonime.app.data.clip.ClipExporter
import com.ninonime.app.data.clip.ClipSource
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.theme.NnIcons
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.player.fmtTime
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.delay
import java.io.File

/** Editor Clip: pilih rentang (3-60 dtk), rasio 16:9 / 9:16, watermark, ekspor, lalu simpan ke Galeri atau bagikan. */
@androidx.annotation.OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClipEditorScreen(src: ClipSource, startMs: Long, endMs: Long, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val dur = src.durMs.coerceAtLeast(ClipExporter.MIN_MS)
    var s by remember { mutableLongStateOf(startMs.coerceIn(0, dur)) }
    var e by remember { mutableLongStateOf(endMs.coerceIn(0, dur)) }
    var vertical by remember { mutableStateOf(false) }
    var wm by remember { mutableStateOf(true) }
    var exporting by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var result by remember { mutableStateOf<File?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var handle by remember { mutableStateOf<ClipExporter.Handle?>(null) }
    var saved by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }

    // pembersihan hasil lama saat editor dibuka; ekspor yang masih berjalan dibatalkan bila editor ditutup
    LaunchedEffect(Unit) { ClipExporter.cleanOld(ctx) }
    DisposableEffect(Unit) { onDispose { handle?.cancel() } }
    LaunchedEffect(exporting) {
        while (exporting) { handle?.progress()?.let { if (it >= 0f) progress = it }; delay(250) }
    }

    fun close() { handle?.cancel(); onClose() }
    val wmText = "NinoNime · ${src.title} Eps ${src.episode}"

    Dialog(onDismissRequest = { if (!exporting) close() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Nn.Bg).statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(CircleShape).clickable { close() }, contentAlignment = Alignment.Center) {
                    Icon(NnIcons.get("x", 2.2f), "Tutup", tint = Nn.Tx, modifier = Modifier.size(22.dp))
                }
                Column(Modifier.weight(1f).padding(start = 6.dp)) {
                    Text("Clip Anime", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
                    Text("${src.title} · Eps ${src.episode}", fontSize = 12.sp, color = Nn.Mu, maxLines = 1)
                }
            }

            val done = result
            if (done == null) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(
                        (if (vertical) Modifier.height(340.dp).aspectRatio(9f / 16f) else Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                            .clip(RoundedCornerShape(14.dp)).background(Color.Black),
                    ) { LoopPlayer(src.url, src.headers, s, e, vertical) }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "${fmtTime(s)} - ${fmtTime(e)} (${((e - s) / 1000f).let { if (it % 1f == 0f) it.toInt().toString() else "%.1f".format(it) }} dtk)",
                    fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
                RangeSlider(
                    value = s.toFloat()..e.toFloat(), valueRange = 0f..dur.toFloat(), enabled = !exporting,
                    onValueChange = { r ->
                        var a = r.start.toLong(); var b = r.endInclusive.toLong()
                        if (a != s) { a = a.coerceAtMost(b - ClipExporter.MIN_MS).coerceAtLeast(b - ClipExporter.MAX_MS).coerceAtLeast(0) }
                        else { b = b.coerceAtLeast(a + ClipExporter.MIN_MS).coerceAtMost(a + ClipExporter.MAX_MS).coerceAtMost(dur) }
                        s = a; e = b
                    },
                    colors = SliderDefaults.colors(thumbColor = Nn.Red, activeTrackColor = Nn.Red, inactiveTrackColor = Nn.S2),
                )
                Text("Durasi minimal 3 detik, maksimal 60 detik.", fontSize = 11.5.sp, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())

                Spacer(Modifier.height(16.dp))
                Text("Rasio", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Mu)
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Opt("16:9 (Asli)", !vertical, !exporting, Modifier.weight(1f)) { vertical = false }
                    Opt("9:16 (Vertikal)", vertical, !exporting, Modifier.weight(1f)) { vertical = true }
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(14.dp))
                        .clickable(enabled = !exporting) { wm = !wm }.padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Watermark", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx)
                        Text(wmText, fontSize = 11.5.sp, color = Nn.Mu, maxLines = 1)
                    }
                    Switch(
                        wm, { wm = it }, enabled = !exporting,
                        colors = SwitchDefaults.colors(checkedTrackColor = Nn.Red, checkedThumbColor = Color.White, uncheckedTrackColor = Nn.S2, uncheckedBorderColor = Nn.Line),
                    )
                }

                Spacer(Modifier.height(18.dp))
                if (exporting) {
                    LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, color = Nn.Red, trackColor = Nn.S2, modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape))
                    Text("Merender clip… ${(progress * 100).toInt()}%", fontSize = 12.5.sp, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                    Spacer(Modifier.height(8.dp))
                    NnButton("Batal", { handle?.cancel(); exporting = false; handle = null }, primary = false)
                } else {
                    err?.let { Text(it, fontSize = 12.5.sp, color = Nn.RedT, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) }
                    NnButton("Ekspor Clip", {
                        err = null; progress = 0f; exporting = true
                        handle = runCatching {
                            ClipExporter.start(
                                ctx, src, s, e, vertical, if (wm) wmText else null,
                                onDone = { f -> exporting = false; handle = null; saved = false; result = f },
                                onError = { m -> exporting = false; handle = null; err = "Ekspor gagal: $m" },
                            )
                        }.getOrElse { ex -> exporting = false; err = "Ekspor gagal: ${ex.message}"; null }
                    })
                }
            } else {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(
                        (if (vertical) Modifier.height(340.dp).aspectRatio(9f / 16f) else Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                            .clip(RoundedCornerShape(14.dp)).background(Color.Black),
                    ) { LoopPlayer(android.net.Uri.fromFile(done).toString(), emptyMap(), 0L, 0L, false) }
                }
                Text("Clip siap · ${(done.length() / 1024)} KB", fontSize = 13.sp, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NnButton(if (saved) "Tersimpan" else "Simpan ke Galeri", {
                        if (!saved) {
                            val name = "NinoNime_${src.title.filter { it.isLetterOrDigit() }.take(24)}_Eps${src.episode}_${System.currentTimeMillis() / 1000}"
                            if (ClipExporter.saveToGallery(ctx, done, name) != null) { saved = true; note = "Tersimpan di Galeri (Movies/NinoNime)"; NnToast.show(note!!) }
                            else note = "Gagal menyimpan ke Galeri."
                        }
                    }, Modifier.weight(1f), primary = false, enabled = !saved)
                    NnButton("Bagikan", { runCatching { ClipExporter.share(ctx, done) }.onFailure { note = "Tidak bisa membuka menu bagikan." } }, Modifier.weight(1f))
                }
                note?.let { Text(it, fontSize = 12.5.sp, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) }
                Spacer(Modifier.height(10.dp))
                NnButton("Edit lagi", { result = null; saved = false; note = null }, primary = false)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Opt(label: String, on: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.clip(shape).background(if (on) Nn.Red.copy(alpha = .18f) else Nn.S1).border(1.dp, if (on) Nn.Red else Nn.Line, shape)
            .clickable(enabled = enabled, onClick = onClick).padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = if (on) Nn.RedT else Nn.Tx) }
}

/**
 * Pemutar pratinjau yang berulang (loop) di rentang [from]..[to] (ms). `to <= 0` = seluruh file (dipakai untuk hasil ekspor).
 * Header asli ikut dibawa untuk stream Direct.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun LoopPlayer(url: String, headers: Map<String, String>, from: Long, to: Long, crop: Boolean) {
    val ctx = LocalContext.current
    val exo = remember(url) {
        val msf = if (url.startsWith("file:")) DefaultMediaSourceFactory(ctx) else {
            val ua = headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value ?: SourceHttp.UA
            DefaultMediaSourceFactory(ctx).setDataSourceFactory(
                OkHttpDataSource.Factory(SourceHttp.client).setUserAgent(ua).setDefaultRequestProperties(headers.filterKeys { !it.equals("User-Agent", true) }),
            )
        }
        ExoPlayer.Builder(ctx).setMediaSourceFactory(msf).build().apply {
            setMediaItem(MediaItem.fromUri(url)); repeatMode = if (to <= 0L) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            if (from > 0) seekTo(from)
            prepare(); playWhenReady = true
        }
    }
    DisposableEffect(exo) { onDispose { exo.release() } }
    if (to > 0L) {
        LaunchedEffect(from, to) { exo.seekTo(from) }
        LaunchedEffect(exo, from, to) {
            while (true) {
                delay(120)
                val p = exo.currentPosition
                if (p >= to || p < from - 800) exo.seekTo(from)
                if (!exo.isPlaying && exo.playbackState == Player.STATE_READY) exo.play()
            }
        }
    }
    AndroidView(
        factory = { c -> PlayerView(c).apply { useController = false; this.player = exo } },
        update = { it.resizeMode = if (crop) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT },
        modifier = Modifier.fillMaxSize(),
    )
}
