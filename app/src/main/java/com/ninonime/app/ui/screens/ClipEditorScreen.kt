package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.ninonime.app.data.clip.ClipExporter
import com.ninonime.app.data.clip.ClipLayout
import com.ninonime.app.data.clip.ClipSource
import com.ninonime.app.data.clip.ClipSubtitleLoader
import com.ninonime.app.data.clip.SubtitleCues
import com.ninonime.app.data.source.MediaHttp
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.theme.NnIcons
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.player.fmtTime
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.delay
import java.io.File

/** Editor Clip: rentang 3-90 dtk (timeline di-zoom), rasio bebas + geser/zoom bingkai, watermark logo, ekspor, simpan/bagikan. */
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
    var ratioKey by remember { mutableStateOf("orig") }
    var freeRatio by remember { mutableFloatStateOf(1f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var cx by remember { mutableFloatStateOf(0.5f) }
    var cy by remember { mutableFloatStateOf(0.5f) }
    var srcW by remember { mutableStateOf(1920) }
    var srcH by remember { mutableStateOf(1080) }
    var wm by remember { mutableStateOf(true) }
    // subtitle terpisah: cue dimuat HANYA saat sakelar dinyalakan (jaringan sama dengan pemutar); 0 belum diminta · 5 memuat · 1 siap · 2 tidak ada · 3 gagal
    var withSub by remember { mutableStateOf(false) }       // bawaan MATI: clip polos; subtitle baru diunduh saat sakelar dinyalakan
    var cues by remember { mutableStateOf<List<SubtitleCues.Cue>>(emptyList()) }
    var subState by remember { mutableIntStateOf(if (src.subtitle != null) 0 else 2) }
    LaunchedEffect(src, withSub) {
        if (withSub && src.subtitle != null && subState != 1 && subState != 2) {      // dibatalkan saat sakelar dimatikan di tengah jalan: muat ulang saat dinyalakan lagi
            subState = 5
            cues = ClipSubtitleLoader.load(src)
            subState = if (cues.isEmpty()) 3 else 1
            if (cues.isEmpty()) withSub = false          // gagal: sakelar kembali mati, ekspor tetap polos
        }
    }
    val subCues = if (withSub && subState == 1) cues else emptyList()
    var exporting by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var result by remember { mutableStateOf<File?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var handle by remember { mutableStateOf<ClipExporter.Handle?>(null) }
    var saved by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableIntStateOf(0) }          // 0 Potong · 1 Rasio · 2 Watermark
    var paused by remember { mutableStateOf(false) }
    var precise by remember { mutableStateOf(false) }     // bagian lipat "Atur Presisi"
    // kendali pratinjau untuk timeline (live scrubbing); posisi awal = menit saat tombol Clip ditekan
    val ctl = remember { PreviewCtl().also { it.posMs = startMs.coerceIn(0, dur) } }

    val aspect = safeAspect(when (ratioKey) {
        "9:16" -> 9f / 16f; "1:1" -> 1f; "4:5" -> 4f / 5f; "free" -> freeRatio
        else -> srcW.coerceAtLeast(1).toFloat() / srcH.coerceAtLeast(1)
    })
    fun resetFrame() { zoom = 1f; cx = 0.5f; cy = 0.5f }
    fun setRange(a: Long, b: Long, follow: Boolean = true) {
        s = a; e = b
        if (follow && (a < wStart || b > wStart + win)) wStart = (a - 30_000L).coerceIn(0, (dur - win).coerceAtLeast(0))
    }

    LaunchedEffect(Unit) { ClipExporter.cleanOld(ctx) }
    DisposableEffect(Unit) { onDispose { handle?.cancel() } }
    LaunchedEffect(exporting) {
        while (exporting) { handle?.progress()?.let { if (it >= 0f) progress = it }; delay(250) }
    }
    fun close() { handle?.cancel(); onClose() }
    fun startExport() {
        err = null; progress = 0f; exporting = true
        handle = runCatching {
            ClipExporter.start(
                ctx, src, s, e, ClipLayout(aspect, safeZoom(zoom), safeUnit(cx), safeUnit(cy), srcW.coerceAtLeast(1), srcH.coerceAtLeast(1)), wm,
                subtitleCues = subCues,
                onDone = { f -> exporting = false; handle = null; saved = false; result = f },
                onError = { m -> exporting = false; handle = null; err = "Ekspor gagal: $m" },
            )
        }.getOrElse { ex -> exporting = false; err = "Ekspor gagal: ${ex.message}"; null }
    }

    Dialog(onDismissRequest = { if (!exporting) close() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val cfg = androidx.compose.ui.platform.LocalConfiguration.current
        val wide = cfg.screenWidthDp >= 720
        val maxPh = if (wide) (cfg.screenHeightDp * 0.62f).dp else 340.dp
        // HP: pratinjau tetap di atas dengan tinggi terbatas supaya panel kontrol di bawahnya tetap lega
        val liveMaxH = if (wide) maxPh else minOf(250f, cfg.screenHeightDp * 0.34f).dp
        val done = result
        Column(Modifier.fillMaxSize().background(Nn.Bg).statusBarsPadding().navigationBarsPadding().padding(horizontal = if (wide) 28.dp else 16.dp)) {
            // ---- Top bar: tutup · judul · Ekspor (pill merah, selalu terlihat) ----
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(CircleShape).clickable { close() }, contentAlignment = Alignment.Center) {
                    Icon(NnIcons.get("x", 2.2f), "Tutup", tint = Nn.Tx, modifier = Modifier.size(22.dp))
                }
                Column(Modifier.weight(1f).padding(start = 6.dp, end = 8.dp)) {
                    Text("Clip Anime", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
                    Text("${src.title} · ${com.ninonime.app.data.EpCode.eps(src.category, src.episode)}", fontSize = 12.sp, color = Nn.Mu, maxLines = 1)
                }
                if (done == null) {
                    val on = !exporting && !(withSub && subState == 5)      // menunggu subtitle hanya bila sakelar ON
                    Box(
                        Modifier.clip(CircleShape).background(if (on) Nn.Red else Nn.S2).clickable(enabled = on) { startExport() }.padding(horizontal = 20.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("Ekspor", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else Nn.Mu) }
                }
            }

            // ---- Pratinjau tetap (tidak ikut tergulung): video, Play/Pause, ringkasan waktu, status ekspor ----
            val previewPart: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
                FramedPlayer(
                    src.url, src.headers, s, e, aspect, zoom, cx, cy, srcW, srcH, !exporting,
                    onSize = { w, h -> if (w > 0 && h > 0 && (w != srcW || h != srcH)) { srcW = w; srcH = h } },
                    onFrame = { z, x, y -> zoom = safeZoom(z); cx = safeUnit(x); cy = safeUnit(y) }, maxH = liveMaxH, paused = paused,
                    onError = { m -> if (err == null) err = m }, hls = src.isHls, ctl = ctl, subCues = subCues,
                )
                // tombol Play/Pause dikunci di tepi kiri; teks waktu mengisi sisanya dengan angka selebar sama,
                // jadi ikon tidak bergeser walau menit/detik berganti
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(Nn.S1).border(1.dp, Nn.Line, CircleShape).clickable { paused = !paused }, contentAlignment = Alignment.Center) {
                        Icon(NnIcons.get(if (paused) "play" else "pause", 2f), if (paused) "Putar" else "Jeda", tint = Nn.Tx, modifier = Modifier.size(20.dp))
                    }
                    Text(
                        "${fmtT(s)} – ${fmtT(e)} · ${fmtDur(e - s)}",
                        fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.weight(1f).padding(start = 8.dp),
                    )
                    // chip cepat CC: sinkron dengan sakelar "Sertakan Subtitle" di tab Tambahan
                    if (src.subtitle != null) {
                        Box(
                            Modifier.padding(start = 8.dp).height(34.dp).clip(RoundedCornerShape(10.dp))
                                .background(if (withSub) Nn.Red else Nn.S1).border(1.dp, if (withSub) Nn.Red else Nn.Line, RoundedCornerShape(10.dp))
                                .clickable(enabled = !exporting) { withSub = !withSub }.padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(if (withSub && subState == 5) "CC…" else if (withSub) "CC On" else "CC Off", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (withSub) Color.White else Nn.Mu, maxLines = 1, softWrap = false) }
                    }
                }
                if (exporting) {
                    LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, color = Nn.Red, trackColor = Nn.S2, modifier = Modifier.padding(top = 10.dp).fillMaxWidth().height(6.dp).clip(CircleShape))
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Merender clip… ${(progress * 100).toInt()}%", fontSize = 12.5.sp, color = Nn.Mu, modifier = Modifier.weight(1f))
                        Text(
                            "Batal", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Nn.RedT,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { handle?.cancel(); exporting = false; handle = null }.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                } else err?.let { Text(it, fontSize = 12.5.sp, color = Nn.RedT, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) }
            }

            // ---- Isi tab (digulir) ----
            val tabBody: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
                when (tab) {
                    0 -> {
                        // posisi klip di episode (kasar)
                        Label("Posisi di episode")
                        val maxStart = (dur - (e - s)).coerceAtLeast(1)
                        Slider(
                            value = s.toFloat().coerceIn(0f, maxStart.toFloat()), valueRange = 0f..maxStart.toFloat(), enabled = !exporting,
                            onValueChange = { v ->
                                // jendela trim ikut bergeser bersama klip: bar merah tetap di tempatnya, hanya nilai waktu (hasil potongan) yang berubah
                                val len = e - s; val ns = v.toLong(); setRange(ns, ns + len, follow = false)
                                wStart = (ns - 30_000L).coerceIn(0, (dur - win).coerceAtLeast(0))
                            },
                            colors = SliderDefaults.colors(thumbColor = Nn.Gold, activeTrackColor = Nn.Gold, inactiveTrackColor = Nn.S2),
                        )
                        // timeline trimmer: strip thumbnail, pegangan awal/akhir, playhead; pratinjau ikut di-seek saat diseret
                        ClipTimeline(src, dur, s, e, wStart, win, !exporting, ctl, paused) { a, b -> setRange(a, b, follow = false) }
                        // durasi cepat
                        Label("Durasi cepat")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(10, 15, 30, 60, 90).forEach { d ->
                                val ms = d * 1000L
                                Opt("$d dtk", (e - s) == ms, !exporting && dur >= ms, Modifier.weight(1f), small = true) {
                                    var a = s; var b = a + ms
                                    if (b > dur) { b = dur; a = (b - ms).coerceAtLeast(0) }
                                    setRange(a, b)
                                }
                            }
                        }
                        // Atur Presisi (lipat, tertutup secara bawaan)
                        Row(
                            Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(14.dp))
                                .clickable { precise = !precise }.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Atur Presisi", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx, modifier = Modifier.weight(1f))
                            Icon(NnIcons.get("down", 2f), if (precise) "Tutup" else "Buka", tint = Nn.Mu, modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = if (precise) 180f else 0f })
                        }
                        if (precise) {
                            Spacer(Modifier.height(10.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Stepper("Mulai", !exporting, Modifier.weight(1f), { setRange((s - 1000).coerceAtLeast(0).coerceAtLeast(e - ClipExporter.MAX_MS), e) }) {
                                    setRange((s + 1000).coerceAtMost(e - ClipExporter.MIN_MS), e)
                                }
                                Stepper("Selesai", !exporting, Modifier.weight(1f), { setRange(s, (e - 1000).coerceAtLeast(s + ClipExporter.MIN_MS)) }) {
                                    setRange(s, (e + 1000).coerceAtMost(dur).coerceAtMost(s + ClipExporter.MAX_MS))
                                }
                            }
                        }
                    }
                    1 -> {
                        Label("Rasio video")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(Triple("orig", "Asli", ""), Triple("9:16", "9:16", "Reels/TikTok"), Triple("1:1", "1:1", ""), Triple("4:5", "4:5", ""), Triple("free", "Bebas", "")).forEach { (k, l, sub) ->
                                RatioChip(l, sub, ratioKey == k, !exporting, Modifier.weight(1f)) {
                                    if (k == "free" && ratioKey != "free") freeRatio = safeAspect(aspect)
                                    if (k != ratioKey) { ratioKey = k; resetFrame() }
                                }
                            }
                        }
                        if (ratioKey == "free") {
                            Label("Rasio bebas: ${"%.2f".format(safeAspect(freeRatio))} : 1 (lebar : tinggi)")
                            Slider(
                                value = safeAspect(freeRatio), valueRange = MIN_ASPECT..2.4f, enabled = !exporting,
                                onValueChange = { freeRatio = safeAspect(it); zoom = safeZoom(zoom) },
                                colors = SliderDefaults.colors(thumbColor = Nn.Gold, activeTrackColor = Nn.Gold, inactiveTrackColor = Nn.S2),
                            )
                        }
                        Text("Geser & cubit video untuk atur bingkai", fontSize = 12.sp, color = Nn.Mu, modifier = Modifier.padding(top = 14.dp))
                        val moved = zoom > 1.01f || cx != 0.5f || cy != 0.5f
                        Box(
                            Modifier.padding(top = 10.dp).clip(RoundedCornerShape(12.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(12.dp))
                                .clickable(enabled = moved && !exporting) { resetFrame() }.padding(horizontal = 16.dp, vertical = 10.dp),
                        ) { Text("Reset posisi", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (moved) Nn.Gold else Nn.Mu) }
                    }
                    else -> {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(14.dp))
                                .clickable(enabled = !exporting) { wm = !wm }.padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Watermark NinoNime", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx)
                                Text("Logo NinoNime, pojok kanan bawah, transparan 50%", fontSize = 11.5.sp, color = Nn.Mu, maxLines = 2)
                            }
                            Switch(
                                wm, { wm = it }, enabled = !exporting,
                                colors = SwitchDefaults.colors(checkedTrackColor = Nn.Red, checkedThumbColor = Color.White, uncheckedTrackColor = Nn.S2, uncheckedBorderColor = Nn.Line),
                            )
                        }
                        if (src.subtitle != null) {
                            Row(
                                Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(14.dp))
                                    .clickable(enabled = !exporting) { withSub = !withSub }.padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("Sertakan Subtitle", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx)
                                    Text(
                                        when {
                                            withSub && subState == 5 -> "Memuat subtitle…"
                                            withSub && subState == 1 -> "${src.subtitle.label} ikut tertanam di video hasil"
                                            subState == 3 -> "Subtitle tidak bisa dimuat, clip dibuat tanpa subtitle"
                                            else -> "Nyalakan untuk menampilkan ${src.subtitle.label} di video hasil"
                                        },
                                        fontSize = 11.5.sp, color = Nn.Mu, maxLines = 2,
                                    )
                                }
                                Switch(
                                    withSub, { withSub = it }, enabled = !exporting,
                                    colors = SwitchDefaults.colors(checkedTrackColor = Nn.Red, checkedThumbColor = Color.White, uncheckedTrackColor = Nn.S2, uncheckedBorderColor = Nn.Line),
                                )
                            }
                        }
                    }
                }
            }

            // ---- Hasil ekspor ----
            val resultPart: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
                done?.let { done ->
                    FramedPlayer(android.net.Uri.fromFile(done).toString(), emptyMap(), 0L, 0L, aspect, 1f, 0.5f, 0.5f, 0, 0, false, onSize = { _, _ -> }, onFrame = { _, _, _ -> }, maxH = maxPh)
                    Text("Clip siap · ${fmtClipSize(done.length())}", fontSize = 13.sp, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NnButton(if (saved) "Tersimpan" else "Simpan ke Galeri", {
                            if (!saved) {
                                val name = "NinoNime_${src.title.filter { it.isLetterOrDigit() }.take(24)}_${com.ninonime.app.data.EpCode.fileTag(src.category, src.episode)}_${System.currentTimeMillis() / 1000}"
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

            val tabBar: @Composable () -> Unit = {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(16.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(Triple("film", "Potong", 0), Triple("square", "Rasio", 1), Triple("image", if (src.subtitle != null) "Tambahan" else "Watermark", 2)).forEach { (ic, l, i) ->
                        val on = tab == i
                        // layar pendek (landscape / HP kecil): ikon dan label sebaris supaya tab bar hemat tinggi
                        val inline = cfg.screenHeightDp < 640
                        val tabMod = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) Nn.Red.copy(alpha = .18f) else Color.Transparent).clickable { tab = i }.padding(vertical = if (inline) 10.dp else 8.dp)
                        val fg = if (on) Nn.RedT else Nn.Mu
                        if (inline) Row(tabMod, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Icon(NnIcons.get(ic, 2f), null, tint = fg, modifier = Modifier.size(18.dp))
                            Text(l, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
                        } else Column(tabMod, horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(NnIcons.get(ic, 2f), null, tint = fg, modifier = Modifier.size(20.dp))
                            Text(l, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1)
                        }
                    }
                }
                // Dialog tidak selalu meneruskan inset bilah navigasi: beri ruang aman tetap supaya tab bar tidak terpotong gestur/tombol sistem
                Spacer(Modifier.height(44.dp).navigationBarsPadding())
            }

            if (done != null) {
                Column(Modifier.weight(1f).fillMaxWidth().widthIn(max = if (wide) 560.dp else 4000.dp).align(Alignment.CenterHorizontally).verticalScroll(rememberScrollState())) {
                    resultPart(); Spacer(Modifier.height(72.dp).navigationBarsPadding())
                }
            } else if (wide) {
                // tablet: pratinjau tetap di kiri, panel 3 tab di kanan
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Column(Modifier.weight(1f).fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) { previewPart(); Spacer(Modifier.height(16.dp)) }
                    Column(Modifier.weight(1f).fillMaxSize()) {
                        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) { tabBody(); Spacer(Modifier.height(16.dp)) }
                        tabBar()
                    }
                }
            } else {
                // HP: pratinjau tetap di atas, isi tab digulir, tab bar di bawah
                Column(Modifier.fillMaxWidth()) { previewPart() }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) { tabBody(); Spacer(Modifier.height(12.dp)) }
                tabBar()
            }
        }
    }
}

/** Ukuran berkas ramah baca: KB bila < 1024 KB, selain itu MB 1 desimal (koma). */
private fun fmtClipSize(bytes: Long): String {
    val kb = bytes / 1024
    return if (kb >= 1024) "%.1f MB".format(java.util.Locale("id", "ID"), bytes / 1048576.0) else "$kb KB"
}

/** Durasi terpilih: "51,3 dtk" (tanpa desimal bila bulat). */
private fun fmtDur(ms: Long): String {
    val v = ms / 1000f
    return if (v % 1f == 0f) "${v.toInt()} dtk" else "%.1f dtk".format(java.util.Locale("id", "ID"), v)
}

@Composable
private fun RatioChip(label: String, sub: String, on: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier.clip(shape).background(if (on) Nn.Red.copy(alpha = .18f) else Nn.S1).border(1.dp, if (on) Nn.Red else Nn.Line, shape)
            .clickable(enabled = enabled, onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (on) Nn.RedT else Nn.Tx, maxLines = 1)
        Text(sub.ifEmpty { " " }, fontSize = 9.sp, color = Nn.Mu, maxLines = 1)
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
    url: String, headers: Map<String, String>, from: Long, to: Long, aspectIn: Float, zoomIn: Float, cxIn: Float, cyIn: Float,
    srcW: Int, srcH: Int, gestures: Boolean, onSize: (Int, Int) -> Unit, onFrame: (Float, Float, Float) -> Unit, maxH: Dp = 340.dp, paused: Boolean = false,
    onError: (String) -> Unit = {}, hls: Boolean = false, ctl: PreviewCtl? = null, subCues: List<SubtitleCues.Cue> = emptyList(),
) {
    val density = LocalDensity.current
    // semua masukan disterilkan: tak pernah <= 0, NaN, atau tak hingga (slider rasio bebas bisa melaju cepat)
    val aspect = safeAspect(aspectIn); val zoom = safeZoom(zoomIn); val cx = safeUnit(cxIn); val cy = safeUnit(cyIn)
    val zS by rememberUpdatedState(zoom); val cxS by rememberUpdatedState(cx); val cyS by rememberUpdatedState(cy)
    val frameS by rememberUpdatedState(onFrame)
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val maxW = if (maxWidth.value.isFinite() && maxWidth.value >= 1f) maxWidth else 320.dp
        val maxHs = if (maxH.value.isFinite() && maxH.value >= 1f) maxH else 340.dp
        var wDp: Dp = maxW; var hDp: Dp = maxW / aspect
        if (hDp > maxHs) { hDp = maxHs; wDp = maxHs * aspect }
        wDp = wDp.coerceAtLeast(1.dp); hDp = hDp.coerceAtLeast(1.dp)
        val hasSize = srcW > 0 && srcH > 0
        val sw = (if (hasSize) srcW else 16).toFloat().coerceAtLeast(1f); val sh = (if (hasSize) srcH else 9).toFloat().coerceAtLeast(1f)
        // ukuran bingkai (piksel sumber) pada zoom 1, lalu skala dp per piksel sumber
        val cw1 = minOf(sw, sh * aspect).coerceAtLeast(1f)
        val k = wDp * (zoom / cw1)                  // dp per px sumber
        val vw = (k * sw).coerceAtLeast(1.dp); val vh = (k * sh).coerceAtLeast(1.dp)
        val halfX = (cw1 / zoom / sw) / 2f; val halfY = (cw1 / zoom / aspect / sh) / 2f
        val ccx = cx.coerceInSafe(halfX, 1f - halfX); val ccy = cy.coerceInSafe(halfY, 1f - halfY)
        // ukuran lapisan video dibuat TETAP (tak bergantung rasio/zoom); bingkai hanya digeser/diskala lewat graphicsLayer,
        // sehingga permukaan decoder tidak diubah ukurannya tiap frame saat slider digeser (memicu galat MediaCodec di MediaTek)
        val baseW = 320.dp; val baseH = (baseW * (sh / sw)).coerceAtLeast(1.dp)
        Box(
            Modifier.size(wDp, hDp).clip(RoundedCornerShape(14.dp)).background(Color.Black).clipToBounds()
                .then(if (!gestures || !hasSize) Modifier else Modifier.pointerInput(aspect, srcW, srcH, wDp) {
                    detectTransformGestures { _, pan, zc, _ ->
                        if (!zc.isFinite() || zc <= 0f || !pan.x.isFinite() || !pan.y.isFinite()) return@detectTransformGestures
                        val nz = safeZoom(zS * zc)
                        val kPx = with(density) { (wDp * (nz / cw1)).toPx() }.coerceAtLeast(0.01f)       // px layar per px sumber
                        val hx = (cw1 / nz / sw) / 2f; val hy = (cw1 / nz / aspect / sh) / 2f
                        frameS(nz, (cxS - pan.x / (kPx * sw)).coerceInSafe(hx, 1f - hx), (cyS - pan.y / (kPx * sh)).coerceInSafe(hy, 1f - hy))
                    }
                }),
            contentAlignment = Alignment.Center,
        ) {
            if (hasSize) {
                val sc = (vw.value / baseW.value).let { if (it.isFinite() && it > 0f) it else 1f }
                val offX = ((0.5f - ccx) * with(density) { vw.toPx() }).let { if (it.isFinite()) it else 0f }
                val offY = ((0.5f - ccy) * with(density) { vh.toPx() }).let { if (it.isFinite()) it else 0f }
                Box(Modifier.requiredSize(baseW, baseH).graphicsLayer { scaleX = sc; scaleY = sc; translationX = offX; translationY = offY }) {
                    LoopPlayer(url, headers, from, to, onSize, paused, stretch = true, onError = onError, hls = hls, ctl = ctl)
                }
            } else LoopPlayer(url, headers, from, to, onSize, paused, onError = onError, hls = hls, ctl = ctl)
            if (subCues.isNotEmpty() && ctl != null) SubtitlePreview(subCues, ctl, hDp)
        }
    }
}

internal const val MIN_ASPECT = 0.4f
internal const val MAX_ASPECT = 2.5f
internal fun safeAspect(v: Float): Float = if (v.isNaN() || v.isInfinite() || v <= 0f) 1f else v.coerceIn(MIN_ASPECT, MAX_ASPECT)
internal fun safeZoom(v: Float): Float = if (v.isNaN() || v.isInfinite()) 1f else v.coerceIn(1f, 4f)
internal fun safeUnit(v: Float): Float = if (v.isNaN() || v.isInfinite()) 0.5f else v.coerceIn(0f, 1f)
/** coerceIn yang tidak melempar bila rentang terbalik (galat pembulatan Float, mis. 0.5000001 > 0.4999999): rentang kosong → titik tengah. */
internal fun Float.coerceInSafe(lo: Float, hi: Float): Float = if (lo.isNaN() || hi.isNaN() || lo > hi) 0.5f else coerceIn(lo, hi)

/**
 * Pemutar pratinjau berulang di rentang [from]..[to] (ms); header asli ikut dibawa untuk stream Direct.
 * [stretch] = lapisan TextureView berukuran tetap yang meregang penuh (bingkai diatur lewat graphicsLayer di FramedPlayer);
 * selain itu TextureView FIT (mis. hasil ekspor). Pembuatan decoder ditunda sebentar agar decoder pemutar utama sempat dilepas,
 * dan semua kegagalan dilaporkan lewat [onError] tanpa melempar (tidak force close).
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun LoopPlayer(
    url: String, headers: Map<String, String>, from: Long, to: Long, onSize: (Int, Int) -> Unit, paused: Boolean = false, stretch: Boolean = false,
    onError: (String) -> Unit = {}, hls: Boolean = false, ctl: PreviewCtl? = null,
) {
    var go by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url) { delay(350); go = true }       // beri waktu pemutar utama melepas decoder 1080p-nya (MediaTek hanya punya sedikit)
    if (!go) { Box(Modifier.fillMaxSize().background(Color.Black)); return }
    LoopPlayerImpl(url, headers, from, to, onSize, paused, stretch, onError, hls, ctl)
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun LoopPlayerImpl(
    url: String, headers: Map<String, String>, from: Long, to: Long, onSize: (Int, Int) -> Unit, paused: Boolean, stretch: Boolean,
    onError: (String) -> Unit, hls: Boolean, ctl: PreviewCtl?,
) {
    val ctx = LocalContext.current
    val pausedS by rememberUpdatedState(paused)
    val onErrorS by rememberUpdatedState(onError)
    val onSizeS by rememberUpdatedState(onSize)
    val exo = remember(url) {
        runCatching {
            // jaringan & MIME sama persis dengan pemutar utama (Referer/Origin, Cookie per host, token sesi; HLS eksplisit)
            val msf = MediaHttp.mediaSourceFactory(ctx, url, headers)
            ExoPlayer.Builder(ctx).setMediaSourceFactory(msf).build().apply {
                setMediaItem(MediaHttp.itemBuilder(url, hls).build()); repeatMode = if (to <= 0L) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                if (from > 0) seekTo(from)
                prepare(); playWhenReady = !paused
            }
        }.getOrNull()
    }
    if (exo == null) {
        LaunchedEffect(url) { onErrorS("Pratinjau tidak bisa dibuka di perangkat ini. Ekspor tetap bisa dicoba.") }
        Box(Modifier.fillMaxSize().background(Color.Black))
        return
    }
    // keluar aplikasi / layar mati / PiP: pratinjau dijeda, dilanjutkan saat kembali (tidak berebut dengan PiP pemutar utama)
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    val active = remember { booleanArrayOf(true) }
    DisposableEffect(owner, exo) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, ev ->
            runCatching {
                if (ev == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { active[0] = false; exo.pause() }
                else if (ev == androidx.lifecycle.Lifecycle.Event.ON_RESUME) { active[0] = true; if (!pausedS) exo.play() }
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    DisposableEffect(exo) {
        val l = object : Player.Listener {
            override fun onVideoSizeChanged(v: androidx.media3.common.VideoSize) { if (v.width > 0 && v.height > 0) onSizeS((v.width * v.pixelWidthHeightRatio).toInt().coerceAtLeast(1), v.height) }
            // decoder kedua gagal dibuka (mis. MediaTek kehabisan decoder keras): lapor, jangan crash
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) { onErrorS("Pratinjau gagal diputar (${error.errorCodeName}). Ekspor tetap bisa dicoba.") }
        }
        exo.addListener(l)
        onDispose { exo.removeListener(l); runCatching { exo.release() } }
    }
    DisposableEffect(exo, ctl) {
        ctl?.exo = exo
        onDispose { ctl?.let { if (it.exo === exo) it.exo = null } }
    }
    LaunchedEffect(paused, exo) { runCatching { if (paused) exo.pause() else if (active[0] && ctl?.scrubbing != true) exo.play() } }
    if (to > 0L) {
        // rentang berubah: kembali ke awal klip (kecuali sedang diseret: pratinjau mengikuti jari, bukan awal klip)
        LaunchedEffect(from, to) { runCatching { if (ctl?.scrubbing != true) exo.seekTo(from) } }
        LaunchedEffect(exo, from, to) {
            while (true) {
                delay(120)
                runCatching {
                    val p = exo.currentPosition
                    ctl?.let { it.posMs = p; it.bufMs = exo.bufferedPosition }
                    if (ctl?.scrubbing == true) return@runCatching
                    if (p >= to || p < from - 800) exo.seekTo(from)
                    if (active[0] && !pausedS && !exo.isPlaying && exo.playbackState == Player.STATE_READY) exo.play()
                }
            }
        }
    }
    if (stretch) AndroidView(
        factory = { c -> android.view.TextureView(c).also { tv -> runCatching { exo.setVideoTextureView(tv) } } },
        onRelease = { tv -> runCatching { exo.clearVideoTextureView(tv) } },
        modifier = Modifier.fillMaxSize(),
    ) else {
        // hasil ekspor: TextureView (bukan SurfaceView PlayerView) supaya frame langsung tampil di dalam Dialog;
        // SurfaceView berada di bawah jendela Dialog yang berlatar penuh sehingga hitam sampai permukaannya dibuat ulang (mis. setelah Bagikan)
        var ar by remember(exo) { mutableFloatStateOf(0f) }
        DisposableEffect(exo) {
            fun read(v: androidx.media3.common.VideoSize) { if (v.width > 0 && v.height > 0) ar = v.width * v.pixelWidthHeightRatio / v.height }
            read(exo.videoSize)
            val l = object : Player.Listener { override fun onVideoSizeChanged(v: androidx.media3.common.VideoSize) = read(v) }
            exo.addListener(l)
            onDispose { exo.removeListener(l) }
        }
        LaunchedEffect(exo) { runCatching { if (to <= 0L) { exo.repeatMode = Player.REPEAT_MODE_ONE; if (!pausedS) exo.playWhenReady = true } } }
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            AndroidView(
                factory = { c -> android.view.TextureView(c).also { tv -> runCatching { exo.setVideoTextureView(tv) } } },
                onRelease = { tv -> runCatching { exo.clearVideoTextureView(tv) } },
                modifier = if (ar.isFinite() && ar > 0f) Modifier.aspectRatio(ar) else Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Kendali pratinjau Clip untuk timeline: referensi ExoPlayer pratinjau, posisi & buffer terkini, dan mode seret (scrub).
 * Selama [scrubbing] pengulangan rentang berhenti dan pratinjau mengikuti [seek] (live scrubbing).
 */
@androidx.annotation.OptIn(UnstableApi::class)
class PreviewCtl {
    internal var exo: ExoPlayer? = null
    var posMs by mutableLongStateOf(0L)
    var bufMs by mutableLongStateOf(0L)
    var scrubbing by mutableStateOf(false)
    private var lastSeek = Long.MIN_VALUE
    fun beginScrub() { scrubbing = true; runCatching { exo?.pause() } }
    fun seek(ms: Long) {
        posMs = ms
        if (ms == lastSeek) return
        lastSeek = ms
        runCatching { exo?.seekTo(ms) }
    }
    /** Lepas jari: lanjut dari [resumeAt] (tetap jeda bila pengguna menjeda). */
    fun endScrub(resumeAt: Long, paused: Boolean) {
        scrubbing = false; lastSeek = Long.MIN_VALUE
        runCatching { exo?.let { it.seekTo(resumeAt); posMs = resumeAt; if (!paused) it.play() } }
    }
}

/** Teks subtitle pratinjau di atas bingkai Clip: mengikuti posisi pemutar pratinjau (waktu media asli, sama dengan cue yang akan dibakar). */
@Composable
private fun BoxScope.SubtitlePreview(cues: List<SubtitleCues.Cue>, ctl: PreviewCtl, frameH: Dp) {
    val t = SubtitleCues.textAt(cues, ctl.posMs) ?: return
    Text(
        t, color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, fontSize = (frameH.value * 0.056f).coerceAtLeast(10f).sp,
        style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, androidx.compose.ui.geometry.Offset(0f, 0f), 6f)),
        modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp).padding(bottom = (frameH.value * 0.05f).dp),
    )
}
