package com.ninonime.desktop.ui.trim

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.BannerRules
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.images.BannerCut
import com.ninonime.desktop.images.Clips
import com.ninonime.desktop.images.FrameRing
import com.ninonime.desktop.images.VideoTool
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.platform.Dirs
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.MainButton
import com.ninonime.desktop.ui.common.SettingsPage
import com.ninonime.desktop.ui.common.Toasts
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val room get() = File(Dirs.cache, "pangkas")

/** Video [f] yang sudah siap digeser-geser: [files] deretan gambar pratinjaunya, [fps] gambar per detik. */
internal class TrimReady(val trim: Trim, val files: List<File>, val fps: Int, val thumbs: List<ImageBitmap>)

/** Memangkas video [f] jadi banner. [onUse] menerima berkas jadi dan bertugas menghapusnya. */
@Composable
internal fun TrimPage(f: File, onClose: () -> Unit, onUse: (File) -> Unit) {
    val nav = LocalNavigator.current
    DisposableEffect(nav) { nav.over = onClose; onDispose { nav.over = null } }
    var ready by remember(f) { mutableStateOf<TrimReady?>(null) }
    var fail by remember(f) { mutableStateOf("") }
    LaunchedEffect(f) {
        val dir = File(room, "gambar-${System.nanoTime()}")
        try {
            withContext(Dispatchers.IO) { room.listFiles().orEmpty().forEach { it.deleteRecursively() } }
            ready = open(f, dir)
            awaitCancellation()
        } catch (e: CancellationException) { throw e } catch (e: Exception) { fail = e.message ?: "Video tidak bisa dibaca." } finally { Boot.scope.launch(Dispatchers.IO) { dir.deleteRecursively() } }
    }
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    var done by remember { mutableFloatStateOf(0f) }
    TrimContent(ready, fail, if (job != null) done else null, { if (job != null) { job?.cancel(); job = null } else onClose() }) { t ->
        done = 0f
        job = scope.launch {
            val out = File(room, "banner-${System.nanoTime()}.mp4"); val aim = BannerRules.estimateBytes(t.video.info, t.length.toLong()).coerceAtLeast(1)
            val watch = launch { while (true) { done = maxOf(done, (out.length().toFloat() / aim).coerceAtMost(.97f)); delay(200) } }
            try { BannerCut.make(f, t.video, t.start.toLong(), t.end.toLong(), t.panX, t.panY, out); onUse(out) }
            catch (e: Exception) { out.delete(); if (e is CancellationException) throw e; Toasts.show(e.message ?: "Video belum berhasil diproses. Coba video lain.") }
            finally { watch.cancel(); job = null }
        }
    }
}

/** Seluruh video diurai kecil-kecil supaya menggeser bagiannya langsung terlihat; video panjang memakai lebih sedikit gambar per detik. */
private suspend fun open(f: File, dir: File): TrimReady {
    val v = VideoTool.probe(f); val sec = v.info.durMs / 1000.0
    val fps = (900 / sec).toInt().coerceIn(1, 15)
    if (!VideoTool.frames(f, dir, fps, 640, v.turn, sec + 1, 240)) error("Video tidak bisa dibaca.")
    return withContext(Dispatchers.Default) {
        val files = Clips.list(dir)
        TrimReady(Trim(v), files, fps, List(minOf(10, files.size)) { i -> FrameRing(200).decode(files[i * files.size / minOf(10, files.size)].readBytes()) })
    }
}

@Composable
internal fun TrimContent(r: TrimReady?, fail: String, work: Float?, onCancel: () -> Unit, onUse: (Trim) -> Unit) = SettingsPage("Pangkas banner", "Pilih paling lama 8 detik. Videonya dipotong 5:4 dan disimpan tanpa suara.", 1040) {
    if (r == null) { Text(fail.ifEmpty { "Membaca video…" }, fontSize = 15.sp, color = if (fail.isEmpty()) Nn.Soft else Nn.RedT); return@SettingsPage }
    val t = r.trim
    var now by remember(r) { mutableStateOf<ImageBitmap?>(null) }
    var paused by remember { mutableStateOf(false) }
    var at by remember(r) { mutableFloatStateOf(0f) }        // posisi di seluruh video, milidetik
    val first = (t.start * r.fps / 1000).toInt().coerceIn(0, r.files.lastIndex); val last = (t.end * r.fps / 1000).toInt().coerceIn(first + 1, maxOf(r.files.size, first + 1))
    LaunchedEffect(r, first, last, paused, work != null) {
        val part = r.files.subList(first, last)
        // sesudah menggeser ujung kanan, yang diputar satu detik terakhirnya dulu
        val from = if (paused) ((at * r.fps / 1000).toInt() - first).coerceIn(0, part.lastIndex) else if (t.tail) maxOf(0, part.size - r.fps) else 0
        if (paused || work != null) { withContext(Dispatchers.Default) { runCatching { FrameRing().decode(part[from].readBytes()) }.getOrNull() }?.let { now = it }; at = (first + from) * 1000f / r.fps }
        else Clips.play(part, r.fps, from, { at = (first + it) * 1000f / r.fps }) { now = it }
    }
    val preview = @Composable { m: Modifier -> TrimPreview(t, now, (at - t.start).coerceIn(0f, t.length), paused, work, { paused = !paused }, m) }
    val side = LocalMetrics.current.content >= 900
    if (side) Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) { preview(Modifier.weight(1.15f)); Controls(r, at, work != null, onCancel, { onUse(t) }, Modifier.weight(1f)) }
    else { preview(Modifier.widthIn(max = 560.dp).fillMaxWidth()); Controls(r, at, work != null, onCancel, { onUse(t) }, Modifier.widthIn(max = 560.dp).fillMaxWidth()) }
}

@Composable
private fun Controls(r: TrimReady, at: Float, busy: Boolean, onCancel: () -> Unit, onUse: () -> Unit, modifier: Modifier) = Column(modifier, Arrangement.spacedBy(18.dp)) {
    val t = r.trim
    TrimStrip(t, r.thumbs, at, !busy)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Fact("Mulai", clock(t.start)); Fact("Selesai", clock(t.end)); Fact("Durasi", "%.1f dtk".format(t.length / 1000)); Fact("Ukuran", "± %.1f MB".format(BannerRules.estimateBytes(t.video.info, t.length.toLong()) / 1_000_000f)) }
    Text("Geser pegangan emas untuk memilih bagiannya, dan seret kotak di video untuk memilih yang terlihat. Garis putus-putus kira-kira bagian yang tampil di HP.", fontSize = 13.5.sp, lineHeight = 20.sp, color = Nn.Mu)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        MainButton("Gunakan", busy = busy, onClick = onUse)
        GhostButton("Batal", onClick = onCancel)
    }
}

@Composable
private fun Fact(label: String, value: String) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(label, fontSize = 12.5.sp, color = Nn.Mu); Text(value, fontSize = 15.sp, fontWeight = FontWeight.Bold)
}
