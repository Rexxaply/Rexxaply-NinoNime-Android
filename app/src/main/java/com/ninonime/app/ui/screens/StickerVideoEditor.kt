package com.ninonime.app.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.ninonime.app.data.StickerClip
import com.ninonime.app.data.StickerVideo
import com.ninonime.app.data.Stickers
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

/**
 * Stiker animasi dari video (.mp4) seperti WhatsApp: pilih potongan 1–6 detik, atur bingkai persegi (geser/cubit),
 * lalu video diubah di HP menjadi WebP animasi < 500 KB dan diunggah lewat [Stickers.create]. Layar lebar (tablet):
 * pratinjau di kiri, pengaturan di kanan.
 */
@Composable
fun StickerVideoEditor(uri: Uri, onDone: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var dur by remember(uri) { mutableLongStateOf(0L) }
    var loaded by remember(uri) { mutableStateOf(false) }
    var len by remember { mutableLongStateOf(4_000L) }
    var start by remember { mutableLongStateOf(0L) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var cx by remember { mutableFloatStateOf(0.5f) }
    var cy by remember { mutableFloatStateOf(0.5f) }
    var srcW by remember { mutableStateOf(0) }
    var srcH by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var upload by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var clip by remember { mutableStateOf<StickerClip?>(null) }
    var preview by remember { mutableStateOf<File?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(uri) {
        dur = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { StickerVideo.durationMs(ctx, uri) }
        loaded = true
        len = len.coerceAtMost(dur.coerceAtLeast(StickerVideo.MIN_MS))
    }
    DisposableEffect(Unit) { onDispose { job?.cancel(); preview?.delete() } }

    val cfg = LocalConfiguration.current
    val wide = cfg.screenWidthDp >= 720
    val maxPh = if (wide) (cfg.screenHeightDp * 0.62f).dp else 300.dp
    fun resetFrame() { zoom = 1f; cx = 0.5f; cy = 0.5f }
    val maxStart = (dur - len).coerceAtLeast(0L)
    val st = start.coerceIn(0L, maxStart)

    fun make() {
        err = null; progress = 0f; busy = true
        job = scope.launch {
            try {
                val c = StickerVideo.make(ctx, uri, st, len, zoom, cx, cy) { progress = it }
                val f = File(ctx.cacheDir, "sticker_video_${System.nanoTime()}.webp").also { it.writeBytes(c.bytes) }
                preview?.takeIf { it != f }?.delete()
                preview = f; clip = c
            } catch (e: CancellationException) { throw e
            } catch (e: Throwable) { err = e.message ?: "Gagal membuat stiker." }
            finally { busy = false }
        }
    }

    val playerPart: @Composable ColumnScope.() -> Unit = {
        FramedPlayer(
            uri.toString(), emptyMap(), st, st + len, 1f, zoom, cx, cy, srcW, srcH, !busy,
            onSize = { w, h -> if (w > 0 && h > 0 && (w != srcW || h != srcH)) { srcW = w; srcH = h } },
            onFrame = { z, x, y -> zoom = z; cx = x; cy = y }, maxH = maxPh,
        )
        Text(
            "Geser dan cubit di video untuk mengatur bagian yang jadi stiker.", fontSize = 11.5.sp, color = Nn.Mu,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
        if (zoom > 1.01f || cx != 0.5f || cy != 0.5f) Text(
            "Reset posisi", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Gold,
            modifier = Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(8.dp)).clickable { resetFrame() }.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }

    val controlsPart: @Composable ColumnScope.() -> Unit = {
        Text(
            "${fmtSec(st)} - ${fmtSec(st + len)} (${fmtSec(len)} dtk)", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Nn.Tx,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        )
        Label("Mulai dari")
        Slider(
            value = st.toFloat(), valueRange = 0f..maxStart.toFloat().coerceAtLeast(1f), enabled = !busy && maxStart > 0,
            onValueChange = { start = it.toLong() },
            colors = SliderDefaults.colors(thumbColor = Nn.Red, activeTrackColor = Nn.Red, inactiveTrackColor = Nn.S2),
        )
        Label("Durasi (maks 6 detik, seperti WhatsApp)")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(2, 3, 4, 5, 6).forEach { d ->
                val ms = d * 1000L
                Opt("$d dtk", len == ms, !busy && dur >= ms, Modifier.weight(1f), small = true) { len = ms }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (busy) {
            LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, color = Nn.Red, trackColor = Nn.S2, modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape))
            Text(
                if (progress < 0.8f) "Mengambil frame… ${(progress / 0.8f * 100).toInt()}%" else "Memadatkan jadi stiker…",
                fontSize = 12.5.sp, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            Spacer(Modifier.height(8.dp))
            NnButton("Batal", { job?.cancel(); busy = false }, primary = false)
        } else {
            err?.let { Text(it, fontSize = 12.5.sp, color = Nn.RedT, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) }
            NnButton("Buat stiker", { make() }, enabled = loaded && dur > 0 && srcW > 0)
            if (loaded && dur <= 0) Text("Video tidak bisa dibaca.", fontSize = 12.sp, color = Nn.RedT, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        }
    }

    val resultPart: @Composable ColumnScope.() -> Unit = {
        val c = clip; val f = preview
        if (c != null && f != null) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(if (wide) 280.dp else 220.dp).clip(RoundedCornerShape(18.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(18.dp)).padding(8.dp)) {
                AsyncImage(f, "Stiker", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
            Text(
                "${c.size} x ${c.size} · ${c.frames} frame · ${c.bytes.size / 1024} KB", fontSize = 13.sp, color = Nn.Mu,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp),
            )
            err?.let { Text(it, fontSize = 12.5.sp, color = Nn.RedT, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) }
            NnButton(if (upload) "Mengunggah…" else "Tambahkan ke stiker", {
                if (upload) return@NnButton
                upload = true; err = null
                scope.launch {
                    try {
                        Stickers.checkAnimated(c.bytes)?.let { throw IllegalStateException(it) }
                        Stickers.create(c.bytes, "")
                        onDone(); NnToast.show("Stiker animasi ditambahkan")
                    } catch (e: CancellationException) { throw e
                    } catch (e: Throwable) { err = e.message ?: "Gagal mengunggah stiker." }
                    finally { upload = false }
                }
            }, busy = upload, enabled = !upload)
            Spacer(Modifier.height(10.dp))
            NnButton("Edit lagi", { clip = null; err = null }, primary = false, enabled = !upload)
        }
    }

    Dialog(onDismissRequest = { if (!busy && !upload) onClose() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Nn.Bg).statusBarsPadding().navigationBarsPadding().padding(horizontal = if (wide) 28.dp else 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(CircleShape).clickable(enabled = !upload) { job?.cancel(); onClose() }, contentAlignment = Alignment.Center) {
                    Icon(NnIcons.get("x", 2.2f), "Tutup", tint = Nn.Tx, modifier = Modifier.size(22.dp))
                }
                Column(Modifier.weight(1f).padding(start = 6.dp)) {
                    Text("Stiker dari video", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
                    Text("Potongan 1–6 detik jadi stiker animasi", fontSize = 12.sp, color = Nn.Mu, maxLines = 1)
                }
            }
            if (clip == null && wide) {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Column(Modifier.weight(1f).fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) { playerPart(); Spacer(Modifier.height(24.dp)) }
                    Column(Modifier.weight(1f).fillMaxSize().verticalScroll(rememberScrollState())) { controlsPart(); Spacer(Modifier.height(32.dp)) }
                }
            } else {
                Column(Modifier.weight(1f).fillMaxWidth().widthIn(max = if (wide) 520.dp else 4000.dp).align(Alignment.CenterHorizontally).verticalScroll(rememberScrollState())) {
                    if (clip == null) { playerPart(); controlsPart() } else resultPart()
                    Spacer(Modifier.height(48.dp))
                }
            }
        }
    }
}

private fun fmtSec(ms: Long): String = "%.1f".format(ms / 1000f)
