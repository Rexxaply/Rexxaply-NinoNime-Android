package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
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
import com.ninonime.app.data.clip.ClipLayout
import com.ninonime.app.data.clip.ClipSource
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.theme.NnIcons
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.player.fmtTime
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.delay
import java.io.File

/** Editor Clip: rentang 3-60 dtk (timeline di-zoom), rasio bebas + geser/zoom bingkai, watermark logo, ekspor, simpan/bagikan. */
@androidx.annotation.OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClipEditorScreen(src: ClipSource, startMs: Long, endMs: Long, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val dur = src.durMs.coerceAtLeast(ClipExporter.MIN_MS)
    var s by remember { mutableLongStateOf(startMs.coerceIn(0, dur)) }
    var e by remember { mutableLongStateOf(endMs.coerceIn(0, dur)) }
    // jendela timeline halus: 2 menit di sekitar klip (geser lewat "Geser klip"), supaya pegangan mudah ditarik
    val win = minOf(dur, 120_000L)
    var wStart by remember { mutableLongStateOf((startMs - 30_000L).coerceIn(0, (dur - win).coerceAtLeast(0))) }
    // zoom timeline: 1x = rentang di jendela 2 menit; 2x/4x/8x = dua slider terpisah (Mulai & Selesai) dengan jendela makin sempit
    var tz by remember { mutableIntStateOf(0) }
    var sAnc by remember { mutableLongStateOf(startMs) }
    var eAnc by remember { mutableLongStateOf(endMs) }
    var dragS by remember { mutableStateOf(false) }
    var dragE by remember { mutableStateOf(false) }
    var ratioKey by remember { mutableStateOf("orig") }
    var freeRatio by remember { mutableFloatStateOf(1f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var cx by remember { mutableFloatStateOf(0.5f) }
    var cy by remember { mutableFloatStateOf(0.5f) }
    var srcW by remember { mutableStateOf(1920) }
    var srcH by remember { mutableStateOf(1080) }
    var wm by remember { mutableStateOf(true) }
    var exporting by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var result by remember { mutableStateOf<File?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var handle by remember { mutableStateOf<ClipExporter.Handle?>(null) }
    var saved by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }

    val aspect = when (ratioKey) {
        "9:16" -> 9f / 16f; "1:1" -> 1f; "4:5" -> 4f / 5f; "free" -> freeRatio
        else -> srcW.toFloat() / srcH.coerceAtLeast(1)
    }
    fun resetFrame() { zoom = 1f; cx = 0.5f; cy = 0.5f }
    fun setRange(a: Long, b: Long, follow: Boolean = true) {
        s = a; e = b
        if (follow && (a < wStart || b > wStart + win)) wStart = (a - 30_000L).coerceIn(0, (dur - win).coerceAtLeast(0))
    }

    LaunchedEffect(s, dragS) { if (!dragS) sAnc = s }
    LaunchedEffect(e, dragE) { if (!dragE) eAnc = e }
    LaunchedEffect(Unit) { ClipExporter.cleanOld(ctx) }
    DisposableEffect(Unit) { onDispose { handle?.cancel() } }
    LaunchedEffect(exporting) {
        while (exporting) { handle?.progress()?.let { if (it >= 0f) progress = it }; delay(250) }
    }
    fun close() { handle?.cancel(); onClose() }

    Dialog(onDismissRequest = { if (!exporting) close() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 720
        val maxPh = if (wide) (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.62f).dp else 340.dp
        Column(Modifier.fillMaxSize().background(Nn.Bg).statusBarsPadding().navigationBarsPadding().padding(horizontal = if (wide) 28.dp else 16.dp)) {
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
            val playerPart: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
                FramedPlayer(
                    src.url, src.headers, s, e, aspect, zoom, cx, cy, srcW, srcH, !exporting,
                    onSize = { w, h -> if (w > 0 && h > 0 && (w != srcW || h != srcH)) { srcW = w; srcH = h } },
                    onFrame = { z, x, y -> zoom = z; cx = x; cy = y }, maxH = maxPh,
                )
                Text(
                    "Geser dan cubit di video untuk mengatur posisi dan zoom.", fontSize = 11.5.sp, color = Nn.Mu,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
                if (zoom > 1.01f || cx != 0.5f || cy != 0.5f) Text(
                    "Reset posisi", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Gold,
                    modifier = Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(8.dp)).clickable { resetFrame() }.padding(horizontal = 10.dp, vertical = 5.dp),
                )

            }
            val controlsPart: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
                Spacer(Modifier.height(10.dp))
                Text(
                    "${fmtT(s)} - ${fmtT(e)} (${((e - s) / 1000f).let { if (it % 1f == 0f) it.toInt().toString() else "%.1f".format(it) }} dtk)",
                    fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )

                // 1) geser seluruh klip di episode (kasar)
                Label("Geser klip di episode")
                val maxStart = (dur - (e - s)).coerceAtLeast(1)
                Slider(
                    value = s.toFloat().coerceIn(0f, maxStart.toFloat()), valueRange = 0f..maxStart.toFloat(), enabled = !exporting,
                    onValueChange = { v ->
                        val len = e - s; val ns = v.toLong(); setRange(ns, ns + len)
                    },
                    colors = SliderDefaults.colors(thumbColor = Nn.Gold, activeTrackColor = Nn.Gold, inactiveTrackColor = Nn.S2),
                )
                // 2) rentang halus + zoom timeline
                Label("Zoom timeline")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("1x", "2x", "4x", "8x").forEachIndexed { i, l -> Opt(l, tz == i, !exporting, Modifier.weight(1f), small = true) { tz = i } }
                }
                if (tz == 0) {
                    Label("Atur mulai dan selesai (${fmtTime(wStart)} - ${fmtTime(wStart + win)})")
                    RangeSlider(
                        value = s.toFloat().coerceIn(wStart.toFloat(), (wStart + win).toFloat())..e.toFloat().coerceIn(wStart.toFloat(), (wStart + win).toFloat()),
                        valueRange = wStart.toFloat()..(wStart + win).toFloat(), enabled = !exporting,
                        onValueChange = { r ->
                            var a = r.start.toLong(); var b = r.endInclusive.toLong()
                            if (a != s) a = a.coerceAtMost(b - ClipExporter.MIN_MS).coerceAtLeast(b - ClipExporter.MAX_MS).coerceAtLeast(0)
                            else b = b.coerceAtLeast(a + ClipExporter.MIN_MS).coerceAtMost(a + ClipExporter.MAX_MS).coerceAtMost(dur)
                            setRange(a, b, follow = false)
                        },
                        colors = SliderDefaults.colors(thumbColor = Nn.Red, activeTrackColor = Nn.Red, inactiveTrackColor = Nn.S2),
                    )
                } else {
                    // jendela sempit di sekitar tiap pegangan (2 menit / 2 / 4 / 8): 1 geseran kecil = beberapa detik saja
                    val w = (win / (1 shl tz)).coerceAtLeast(2_000L)
                    val sLo = (sAnc - w / 2).coerceIn(0, (dur - w).coerceAtLeast(0)); val eLo = (eAnc - w / 2).coerceIn(0, (dur - w).coerceAtLeast(0))
                    Label("Mulai: ${fmtT(s)}  (jendela ${w / 1000} dtk)")
                    Slider(
                        value = s.toFloat().coerceIn(sLo.toFloat(), (sLo + w).toFloat()), valueRange = sLo.toFloat()..(sLo + w).toFloat(), enabled = !exporting,
                        onValueChange = { v -> dragS = true; setRange(v.toLong().coerceAtMost(e - ClipExporter.MIN_MS).coerceAtLeast(e - ClipExporter.MAX_MS).coerceAtLeast(0), e, follow = false) },
                        onValueChangeFinished = { dragS = false; sAnc = s },
                        colors = SliderDefaults.colors(thumbColor = Nn.Red, activeTrackColor = Nn.Red, inactiveTrackColor = Nn.S2),
                    )
                    Label("Selesai: ${fmtT(e)}  (jendela ${w / 1000} dtk)")
                    Slider(
                        value = e.toFloat().coerceIn(eLo.toFloat(), (eLo + w).toFloat()), valueRange = eLo.toFloat()..(eLo + w).toFloat(), enabled = !exporting,
                        onValueChange = { v -> dragE = true; setRange(s, v.toLong().coerceAtLeast(s + ClipExporter.MIN_MS).coerceAtMost(s + ClipExporter.MAX_MS).coerceAtMost(dur), follow = false) },
                        onValueChangeFinished = { dragE = false; eAnc = e },
                        colors = SliderDefaults.colors(thumbColor = Nn.Red, activeTrackColor = Nn.Red, inactiveTrackColor = Nn.S2),
                    )
                }
                // 3) langkah 1 detik + durasi cepat
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stepper("Mulai", !exporting, Modifier.weight(1f), { setRange((s - 1000).coerceAtLeast(0).coerceAtLeast(e - ClipExporter.MAX_MS), e) }) {
                        setRange((s + 1000).coerceAtMost(e - ClipExporter.MIN_MS), e)
                    }
                    Stepper("Selesai", !exporting, Modifier.weight(1f), { setRange(s, (e - 1000).coerceAtLeast(s + ClipExporter.MIN_MS)) }) {
                        setRange(s, (e + 1000).coerceAtMost(dur).coerceAtMost(s + ClipExporter.MAX_MS))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(5, 10, 15, 30, 60).forEach { d ->
                        val ms = d * 1000L
                        Opt("$d dtk", (e - s) == ms, !exporting && dur >= ms, Modifier.weight(1f), small = true) {
                            var a = s; var b = a + ms
                            if (b > dur) { b = dur; a = (b - ms).coerceAtLeast(0) }
                            setRange(a, b)
                        }
                    }
                }

                Label("Rasio")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("orig" to "Asli", "9:16" to "9:16", "1:1" to "1:1", "4:5" to "4:5", "free" to "Bebas").forEach { (k, l) ->
                        Opt(l, ratioKey == k, !exporting, Modifier.weight(1f), small = true) {
                            if (k == "free" && ratioKey != "free") freeRatio = aspect
                            if (k != ratioKey) { ratioKey = k; resetFrame() }
                        }
                    }
                }
                if (ratioKey == "free") {
                    Label("Rasio bebas: ${"%.2f".format(freeRatio)} : 1 (lebar : tinggi)")
                    Slider(
                        value = freeRatio, valueRange = 0.4f..2.4f, enabled = !exporting,
                        onValueChange = { freeRatio = it; zoom = zoom.coerceAtLeast(1f) },
                        colors = SliderDefaults.colors(thumbColor = Nn.Gold, activeTrackColor = Nn.Gold, inactiveTrackColor = Nn.S2),
                    )
                }

                Row(
                    Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(14.dp))
                        .clickable(enabled = !exporting) { wm = !wm }.padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Watermark", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx)
                        Text("Logo NinoNime, pojok kanan bawah, transparan 50%", fontSize = 11.5.sp, color = Nn.Mu, maxLines = 1)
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
                                ctx, src, s, e, ClipLayout(aspect, zoom, cx, cy, srcW, srcH), wm,
                                onDone = { f -> exporting = false; handle = null; saved = false; result = f },
                                onError = { m -> exporting = false; handle = null; err = "Ekspor gagal: $m" },
                            )
                        }.getOrElse { ex -> exporting = false; err = "Ekspor gagal: ${ex.message}"; null }
                    })
                }
            }
            val resultPart: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
            done?.let { done ->
                // hasil: pratinjau berulang pada rasio yang dipilih
                FramedPlayer(android.net.Uri.fromFile(done).toString(), emptyMap(), 0L, 0L, aspect, 1f, 0.5f, 0.5f, 0, 0, false, onSize = { _, _ -> }, onFrame = { _, _, _ -> }, maxH = maxPh)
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
            }
            if (done == null && wide) {
                // tablet / layar lebar: pratinjau di kiri (tetap terlihat), pengaturan di kanan yang digulir
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Column(Modifier.weight(1f).fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) { playerPart(); Spacer(Modifier.height(24.dp)) }
                    Column(Modifier.weight(1f).fillMaxSize().verticalScroll(rememberScrollState())) { controlsPart(); Spacer(Modifier.height(32.dp)) }
                }
            } else {
                Column(
                    Modifier.weight(1f).fillMaxWidth().widthIn(max = if (wide) 560.dp else 4000.dp).align(Alignment.CenterHorizontally).verticalScroll(rememberScrollState()),
                ) {
                    if (done == null) { playerPart(); controlsPart() } else resultPart()
                    Spacer(Modifier.height(72.dp).navigationBarsPadding())
                }
            }
        }
    }
}

private fun fmtT(ms: Long): String = fmtTime(ms) + "." + ((ms % 1000) / 100)

@Composable
internal fun Label(t: String) = Text(t, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Mu, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))

@Composable
internal fun Opt(label: String, on: Boolean, enabled: Boolean, modifier: Modifier, small: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(if (small) 12.dp else 14.dp)
    Box(
        modifier.clip(shape).background(if (on) Nn.Red.copy(alpha = .18f) else Nn.S1).border(1.dp, if (on) Nn.Red else Nn.Line, shape)
            .clickable(enabled = enabled, onClick = onClick).padding(vertical = if (small) 10.dp else 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, fontSize = if (small) 12.5.sp else 13.5.sp, fontWeight = FontWeight.SemiBold, color = if (on) Nn.RedT else Nn.Tx, maxLines = 1) }
}

/** Langkah 1 detik: tombol "-" dan "+" dengan judul di tengah. */
@Composable
private fun Stepper(title: String, enabled: Boolean, modifier: Modifier, minus: () -> Unit, plus: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(modifier.clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clickable(enabled = enabled, onClick = minus), contentAlignment = Alignment.Center) { Text("-1s", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nn.Tx) }
        Text(title, fontSize = 12.5.sp, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        Box(Modifier.size(44.dp).clickable(enabled = enabled, onClick = plus), contentAlignment = Alignment.Center) { Text("+1s", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nn.Tx) }
    }
}

/**
 * Pratinjau berbingkai [aspect] (lebar/tinggi): video diperbesar [zoom]x dan digeser sehingga titik tengah bingkai = ([cx],[cy])
 * (0..1 dari video sumber); sama persis dengan potongan yang diekspor. Seret = geser, cubit = zoom. Rentang [from]..[to] diulang
 * (`to <= 0` = seluruh file, mis. hasil ekspor).
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun FramedPlayer(
    url: String, headers: Map<String, String>, from: Long, to: Long, aspect: Float, zoom: Float, cx: Float, cy: Float,
    srcW: Int, srcH: Int, gestures: Boolean, onSize: (Int, Int) -> Unit, onFrame: (Float, Float, Float) -> Unit, maxH: Dp = 340.dp,
) {
    val density = LocalDensity.current
    val zS by rememberUpdatedState(zoom); val cxS by rememberUpdatedState(cx); val cyS by rememberUpdatedState(cy)
    val frameS by rememberUpdatedState(onFrame)
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val maxW = maxWidth
        var wDp: Dp = maxW; var hDp: Dp = maxW / aspect
        if (hDp > maxH) { hDp = maxH; wDp = maxH * aspect }
        val hasSize = srcW > 0 && srcH > 0
        val sw = (if (hasSize) srcW else 16).toFloat(); val sh = (if (hasSize) srcH else 9).toFloat()
        // ukuran bingkai (piksel sumber) pada zoom 1, lalu skala dp per piksel sumber
        val cw1 = minOf(sw, sh * aspect)
        val k = wDp * (zoom / cw1)                  // dp per px sumber
        val vw = k * sw; val vh = k * sh
        val halfX = (cw1 / zoom / sw) / 2f; val halfY = (cw1 / zoom / aspect / sh) / 2f
        val ccx = cx.coerceIn(halfX, 1f - halfX); val ccy = cy.coerceIn(halfY, 1f - halfY)
        Box(
            Modifier.size(wDp, hDp).clip(RoundedCornerShape(14.dp)).background(Color.Black).clipToBounds()
                .then(if (!gestures || !hasSize) Modifier else Modifier.pointerInput(aspect, srcW, srcH, wDp) {
                    detectTransformGestures { _, pan, zc, _ ->
                        val nz = (zS * zc).coerceIn(1f, 4f)
                        val kPx = with(density) { (wDp * (nz / cw1)).toPx() }       // px layar per px sumber
                        val hx = (cw1 / nz / sw) / 2f; val hy = (cw1 / nz / aspect / sh) / 2f
                        frameS(nz, (cxS - pan.x / (kPx * sw)).coerceIn(hx, 1f - hx), (cyS - pan.y / (kPx * sh)).coerceIn(hy, 1f - hy))
                    }
                }),
            contentAlignment = Alignment.Center,
        ) {
            if (hasSize) Box(Modifier.requiredSize(vw, vh).offset { IntOffset(((0.5f - ccx) * vw.toPx()).toInt(), ((0.5f - ccy) * vh.toPx()).toInt()) }) {
                LoopPlayer(url, headers, from, to, onSize)
            } else LoopPlayer(url, headers, from, to, onSize)
        }
    }
}

/** Pemutar pratinjau berulang di rentang [from]..[to] (ms); header asli ikut dibawa untuk stream Direct. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun LoopPlayer(url: String, headers: Map<String, String>, from: Long, to: Long, onSize: (Int, Int) -> Unit) {
    val ctx = LocalContext.current
    val exo = remember(url) {
        val msf = if (!url.startsWith("http")) DefaultMediaSourceFactory(ctx) else {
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
    // keluar aplikasi / layar mati / PiP: pratinjau dijeda, dilanjutkan saat kembali (tidak berebut dengan PiP pemutar utama)
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    val active = remember { booleanArrayOf(true) }
    DisposableEffect(owner, exo) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, ev ->
            if (ev == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { active[0] = false; exo.pause() }
            else if (ev == androidx.lifecycle.Lifecycle.Event.ON_RESUME) { active[0] = true; exo.play() }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    DisposableEffect(exo) {
        val l = object : Player.Listener {
            override fun onVideoSizeChanged(v: androidx.media3.common.VideoSize) { if (v.width > 0 && v.height > 0) onSize((v.width * v.pixelWidthHeightRatio).toInt(), v.height) }
        }
        exo.addListener(l)
        onDispose { exo.removeListener(l); exo.release() }
    }
    if (to > 0L) {
        LaunchedEffect(from, to) { exo.seekTo(from) }
        LaunchedEffect(exo, from, to) {
            while (true) {
                delay(120)
                val p = exo.currentPosition
                if (p >= to || p < from - 800) exo.seekTo(from)
                if (active[0] && !exo.isPlaying && exo.playbackState == Player.STATE_READY) exo.play()
            }
        }
    }
    AndroidView(
        factory = { c -> PlayerView(c).apply { useController = false; resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT; this.player = exo } },
        modifier = Modifier.fillMaxSize(),
    )
}
