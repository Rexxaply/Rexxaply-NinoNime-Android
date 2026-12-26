package com.ninonime.desktop.ui.download

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.download.BatchDownload
import com.ninonime.app.data.source.alqanime.AlqanimeParser
import com.ninonime.app.data.source.alqanime.AlqanimeSource
import com.ninonime.app.data.source.kusonime.KusonimeSource
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.Toasts
import java.util.Locale

/** Ukuran berkas ringkas; sama dengan `mbText` di HP. */
internal fun mbText(b: Long): String {
    if (b <= 0) return "0 MB"
    val m = b / 1048576.0
    return if (m >= 1000) String.format(Locale.US, "%.1f GB", m / 1024) else if (m < 10) String.format(Locale.US, "%.1f MB", m) else "${m.toInt()} MB"
}

/** Bagian "Arsip Batch" di Info Anime. Tersembunyi sendiri bila judul tidak punya tautan batch. */
@Composable
fun AlqanimeBatchSection(a: Anime, modifier: Modifier = Modifier) {
    if (a.category == ContentCategory.MATURE) return
    BatchArchiveContent(a, inSheet = false, onStarted = {}, modifier = modifier)
}

/** Dialog pilih resolusi arsip Batch, dipakai saat streaming gagal/kosong di pemutar. */
@Composable
fun AlqanimeBatchDialog(a: Anime, onDismiss: () -> Unit) {
    if (a.category == ContentCategory.MATURE) { LaunchedEffect(Unit) { onDismiss() }; return }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .62f)).pointerInput(Unit) { detectTapGestures { onDismiss() } })
        Column(
            Modifier.padding(24.dp).widthIn(max = 620.dp).fillMaxWidth().heightIn(max = 680.dp)
                .background(Nn.S1, RoundedCornerShape(24.dp)).border(1.dp, Nn.Line, RoundedCornerShape(24.dp))
                .pointerInput(Unit) { detectTapGestures {} }
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BatchArchiveContent(a, inSheet = true, onStarted = onDismiss, onClose = onDismiss)
        }
    }
}

@Composable
fun BatchArchiveContent(
    a: Anime, inSheet: Boolean = false, onStarted: () -> Unit = {}, modifier: Modifier = Modifier, onClose: (() -> Unit)? = null,
) {
    var options by remember(a.id) { mutableStateOf<List<Pair<String, String>>?>(null) }
    var err by remember(a.id) { mutableStateOf<String?>(null) }
    var retry by remember(a.id) { mutableIntStateOf(0) }
    LaunchedEffect(a.id, a.sourceKey, retry) {
        options = null; err = null
        val alqResult: Pair<List<String>, String?> = if (a.sourceId == AlqanimeSource.sourceId) {
            runCatching { AlqanimeSource.batchQualities(a.sourceKey) }
                .fold({ it to null }, { emptyList<String>() to (it.message ?: "Gagal memeriksa tautan batch NinoNime 5.") })
        } else emptyList<String>() to null
        val kusResult: Pair<List<String>, String?> =
            runCatching { KusonimeSource.batchQualities(a) }
                .fold({ it to null }, { emptyList<String>() to (it.message ?: "Gagal memeriksa tautan batch Kusonime.") })
        val merged = LinkedHashMap<String, String>()
        alqResult.first.forEach { merged[it] = BatchDownload.BATCH_ALQANIME }
        kusResult.first.forEach { if (it !in merged) merged[it] = BatchDownload.BATCH_KUSONIME }
        if (merged.isEmpty() && (alqResult.second != null || kusResult.second != null)) {
            err = alqResult.second ?: kusResult.second
        } else {
            options = merged.entries
                .sortedWith(compareByDescending<Map.Entry<String, String>> { AlqanimeParser.heightOf(it.key) }.thenBy { it.key })
                .map { it.key to it.value }
        }
    }
    val jobs = BatchDownload.jobs.filter { it.animeId == a.id }
    val show = inSheet || options?.isNotEmpty() == true || jobs.isNotEmpty()
    if (!show && err == null) return
    val card = RoundedCornerShape(16.dp)
    Column(
        if (inSheet) modifier.fillMaxWidth()
        else modifier.fillMaxWidth().clip(card).background(Nn.S1).border(1.dp, Nn.Line, card).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Ic("cloud", null, 18.dp, Nn.Gold)
            Column(Modifier.weight(1f)) {
                Text("Arsip Batch (offline)", fontSize = if (inSheet) 18.sp else 15.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
                Text(if (inSheet) a.title else "Arsip .zip/.rar/.7z atau paket subtitle softsub", fontSize = 12.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (onClose != null) IconBtn("x", "Tutup", size = 38.dp, onClick = onClose)
        }
        when {
            options == null && err == null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(Modifier.size(16.dp), color = Nn.RedT, strokeWidth = 2.dp)
                Text("Memeriksa tautan batch…", fontSize = 12.5.sp, color = Nn.Soft)
            }
            options == null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(err ?: "Tautan batch belum bisa dimuat.", fontSize = 12.5.sp, color = Nn.Mu, modifier = Modifier.weight(1f, fill = false))
                Text("Coba lagi", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.RedT, modifier = Modifier.clickable { retry++ })
            }
            options!!.isEmpty() && jobs.isEmpty() -> Text("Belum ada tautan arsip Batch untuk judul ini.", fontSize = 12.5.sp, color = Nn.Mu)
            else -> {
                if (options!!.isNotEmpty()) {
                    Text("Pilih resolusi atau paket subtitle", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Nn.Soft)
                    val chips = options!!.chunked(2)
                    chips.forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (q, src) ->
                                val active = BatchDownload.activeJob(a.id, q) != null
                                val downloaded = BatchDownload.isDownloaded(a, q)
                                val locked = active || downloaded
                                val shape = RoundedCornerShape(14.dp)
                                val bg = when {
                                    downloaded -> Nn.Ok.copy(alpha = .14f)
                                    active -> Nn.Red.copy(alpha = .14f)
                                    else -> Nn.S2
                                }
                                val line = when {
                                    downloaded -> Nn.Ok.copy(alpha = .45f)
                                    active -> Nn.RedT.copy(alpha = .5f)
                                    else -> Nn.Line
                                }
                                Row(
                                    Modifier.weight(1f).clip(shape).background(bg).border(1.dp, line, shape)
                                        .clickable(enabled = !locked) {
                                            val j = BatchDownload.start(a, q, src)
                                            if (j == null) {
                                                Toasts.show("Batch $q sudah tersimpan offline")
                                            } else {
                                                Toasts.show(
                                                    if (j.state == BatchDownload.St.ERROR) j.err.ifBlank { "Batch $q gagal dimulai" }
                                                    else "Batch $q masuk antrean unduhan",
                                                )
                                                onStarted()
                                            }
                                        }.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(q, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = when { downloaded -> Nn.Ok; active -> Nn.RedT; else -> Nn.Tx })
                                        Text(
                                            when {
                                                downloaded -> "Sudah diunduh"
                                                active -> "Sedang diunduh…"
                                                src == BatchDownload.BATCH_KUSONIME -> "Kusonime"
                                                else -> "NinoNime 5"
                                            },
                                            fontSize = 10.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (downloaded) Ic("check", "Sudah diunduh", 17.dp, Nn.Ok)
                                    else Ic("cloud", null, 17.dp, if (active) Nn.RedT else Nn.Gold)
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    Text(
                        "Arsip ZIP/RAR/7Z diunduh di latar belakang lalu diekstrak otomatis (password alqanime.net / kusonime.com bila dikunci) dan masuk Unduhan Offline. Paket Subtitle (Softsub) memasangkan .ass/.srt/.vtt ke episode offline sesuai nomor episode.",
                        fontSize = 11.sp, color = Nn.Mu,
                    )
                }
                jobs.forEach { j -> BatchJobRow(j) }
            }
        }
    }
}

@Composable
internal fun BatchJobRow(j: BatchDownload.Job, showTitle: Boolean = false) {
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Nn.S2).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (showTitle) Text(j.title, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Batch ${j.quality}", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val info = when (j.state) {
                    BatchDownload.St.QUEUED -> "Menunggu antrean"
                    BatchDownload.St.RUNNING -> {
                        val base = j.statusText.ifBlank { "Mengunduh…" }
                        if (j.total > 0) "$base ${(j.fraction * 100).toInt()}% · ${mbText(j.done)} / ${mbText(j.total)}" +
                            if (j.speed > 0) " · ${String.format(Locale.US, "%.1f", j.speed / 1048576.0)} MB/s" else ""
                        else base
                    }
                    BatchDownload.St.PAUSED -> "Dijeda · ${mbText(j.done)}"
                    BatchDownload.St.DONE -> j.note.ifBlank { "Selesai" }
                    BatchDownload.St.ERROR -> "Gagal: ${j.err.ifBlank { "Coba lagi" }}"
                }
                Text(
                    info, fontSize = 11.5.sp,
                    color = when (j.state) {
                        BatchDownload.St.ERROR -> Nn.RedT
                        BatchDownload.St.DONE -> Nn.Ok
                        else -> Nn.Mu
                    },
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
            }
            when (j.state) {
                BatchDownload.St.RUNNING, BatchDownload.St.QUEUED -> RoundAct("pause", "Jeda batch") { BatchDownload.pause(j) }
                BatchDownload.St.PAUSED, BatchDownload.St.ERROR -> RoundAct("play", "Lanjutkan batch", Nn.Gold) { BatchDownload.resume(j) }
                BatchDownload.St.DONE -> RoundAct("x", "Tutup pemberitahuan", Nn.Mu) { BatchDownload.cancel(j) }
            }
            if (j.state == BatchDownload.St.RUNNING || j.state == BatchDownload.St.QUEUED || j.state == BatchDownload.St.PAUSED)
                RoundAct("x", "Batalkan batch", Nn.RedT) { BatchDownload.cancel(j) }
        }
        if (j.state == BatchDownload.St.RUNNING || j.state == BatchDownload.St.PAUSED) Bar(j.fraction, if (j.state == BatchDownload.St.PAUSED) Nn.Mu else Nn.Red)
    }
}

@Composable
internal fun Bar(frac: Float, color: Color) {
    val f by animateFloatAsState(frac.coerceIn(0f, 1f), tween(300), label = "bar")
    Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Nn.S2)) {
        Box(Modifier.fillMaxWidth(f).height(5.dp).clip(CircleShape).background(color))
    }
}

@Composable
internal fun RoundAct(icon: String, desc: String, tint: Color = Nn.Soft, onClick: () -> Unit) =
    Box(Modifier.size(38.dp).clip(CircleShape).background(Nn.S2).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Ic(icon, desc, 17.dp, tint)
    }
