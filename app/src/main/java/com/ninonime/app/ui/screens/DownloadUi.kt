package com.ninonime.app.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.MatureMode
import com.ninonime.app.data.download.Downloads
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.NnAlert
import com.ninonime.app.ui.common.NnTextButton
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.player.PIcons
import com.ninonime.app.ui.player.PlayerHost
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch
import java.util.Locale

private enum class DlState { IDLE, WAIT, PROG, PAUSED, DONE }

internal fun mbText(b: Long): String {
    if (b <= 0) return "0 MB"
    val m = b / 1048576.0
    return if (m >= 1000) String.format(Locale.US, "%.1f GB", m / 1024) else if (m < 10) String.format(Locale.US, "%.1f MB", m) else "${m.toInt()} MB"
}

/**
 * Tombol unduh satu episode. Animasi: idle (panah unduh) → antre (cincin berputar) → progres (cincin terisi + persen) → selesai (centang memantul).
 * Ketuk: idle = pilih resolusi, progres = jeda, jeda = lanjut, antre = batal, selesai = tanya hapus. 18+ tidak punya tombol ini.
 */
@Composable
fun EpDownloadButton(a: Anime, n: Int, info: EpInfo?, modifier: Modifier = Modifier, size: Dp = 36.dp) {
    if (a.category == ContentCategory.MATURE) return
    val job = Downloads.jobs.firstOrNull { it.animeId == a.id && it.episode == n }
    val item = Downloads.items.firstOrNull { it.animeId == a.id && it.episode == n }
    val st = when {
        item != null -> DlState.DONE
        job == null -> DlState.IDLE
        job.state == Downloads.St.QUEUED -> DlState.WAIT
        job.state == Downloads.St.RUNNING -> DlState.PROG
        else -> DlState.PAUSED
    }
    val target = job?.fraction ?: if (item != null) 1f else 0f
    val p by animateFloatAsState(target, tween(350), label = "dlp")
    val spinV = if (st == DlState.WAIT) rememberInfiniteTransition(label = "dls").animateFloat(0f, 360f, infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart), label = "dlr").value else 0f
    val pop by animateFloatAsState(if (st == DlState.DONE) 1f else .6f, spring(dampingRatio = .45f, stiffness = Spring.StiffnessMedium), label = "dlpop")
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var picks by remember { mutableStateOf<List<VideoStream>?>(null) }
    var askDelete by remember { mutableStateOf(false) }

    fun start(s: VideoStream) {
        val ok = Downloads.enqueue(a, n, info?.key.orEmpty(), s)
        NnToast.show(if (ok) "Eps $n (${s.quality}) masuk antrean unduhan" else "Episode ini sudah diunduh atau ada di antrean")
    }
    fun begin() {
        if (busy) return
        if (a.category == ContentCategory.MATURE && !MatureMode.show) return
        busy = true
        scope.launch {
            val l = runCatching { Downloads.candidates(a, n, info) }
            busy = false
            val list = l.getOrNull().orEmpty()
            when {
                list.isEmpty() -> NnToast.show(if (l.isFailure) "Gagal memuat server. Coba lagi." else "Tidak ada server Direct untuk diunduh (hanya server WEB)")
                list.size == 1 -> start(list[0])
                else -> picks = list
            }
        }
    }

    val ring = if (st == DlState.DONE) Nn.Ok else if (st == DlState.PAUSED) Nn.Gold else Nn.Red
    Box(
        modifier.size(size).clip(CircleShape).background(Nn.S2).clickable {
            when (st) {
                DlState.IDLE -> begin()
                DlState.WAIT -> job?.let { Downloads.cancel(it) }
                DlState.PROG -> job?.let { Downloads.pause(it) }
                DlState.PAUSED -> job?.let { Downloads.resume(it) }
                DlState.DONE -> askDelete = true
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize().padding(3.dp)) {
            val w = 2.4.dp.toPx()
            val box = Size(this.size.width - w, this.size.height - w)
            val tl = Offset(w / 2, w / 2)
            if (st != DlState.IDLE) drawArc(Color.White.copy(alpha = .10f), 0f, 360f, false, tl, box, style = Stroke(w))
            when (st) {
                DlState.WAIT -> drawArc(ring, spinV, 90f, false, tl, box, style = Stroke(w, cap = StrokeCap.Round))
                DlState.PROG, DlState.PAUSED -> drawArc(ring, -90f, 360f * p.coerceAtLeast(.02f), false, tl, box, style = Stroke(w, cap = StrokeCap.Round))
                DlState.DONE -> drawArc(ring, -90f, 360f, false, tl, box, style = Stroke(w, cap = StrokeCap.Round))
                DlState.IDLE -> Unit
            }
        }
        Crossfade(st, label = "dlc") { s ->
            when (s) {
                DlState.IDLE -> Icon(PIcons.get("download", 2.2f), "Unduh episode", tint = if (busy) Nn.Mu else Nn.Soft, modifier = Modifier.size(size * .42f))
                DlState.WAIT -> Icon(PIcons.get("download", 2.2f), "Menunggu antrean", tint = Nn.Mu, modifier = Modifier.size(size * .36f))
                DlState.PROG -> Text("${(p * 100).toInt()}", fontSize = (size.value * .3f).sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 1, softWrap = false)
                DlState.PAUSED -> Icon(NnIcons.get("play", 2.4f), "Lanjutkan", tint = Nn.Gold, modifier = Modifier.size(size * .42f))
                DlState.DONE -> Icon(NnIcons.get("check", 2.6f), "Tersimpan", tint = Nn.Ok, modifier = Modifier.size(size * .46f).scale(pop))
            }
        }
    }

    picks?.let { l -> ResolutionPicker(a, n, l, onPick = { picks = null; start(it) }, onDismiss = { picks = null }) }
    if (askDelete) NnAlert(
        onDismissRequest = { askDelete = false }, danger = true,
        title = { Text("Hapus unduhan?") },
        text = { Text("Episode $n akan dihapus dari HP. Kamu masih bisa menontonnya online atau mengunduh ulang.") },
        confirmButton = { NnTextButton(onClick = { askDelete = false; item?.let { Downloads.delete(it) } }) { Text("Hapus") } },
        dismissButton = { NnTextButton(onClick = { askDelete = false }) { Text("Batal") } },
    )
}

/** Pilih resolusi (dengan nama server) dari stream Direct yang bisa diunduh. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResolutionPicker(a: Anime, n: Int, list: List<VideoStream>, onPick: (VideoStream) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1A1D29), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 18.dp)) {
            Text("Unduh episode $n", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
            Text("${a.title} · pilih resolusi", fontSize = 12.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 10.dp))
            LazyColumn(Modifier.fillMaxWidth().height((list.size * 64 + 8).coerceAtMost(420).dp)) {
                items(list) { s ->
                    val shape = RoundedCornerShape(14.dp)
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable { onPick(s) }.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(s.quality.ifBlank { "Direct" }, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
                            Text(s.serverName.replace(Regex("""\s+#\d+$"""), ""), fontSize = 12.sp, color = Nn.Mu)
                        }
                        Text("Direct", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Nn.Gold,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Nn.Gold.copy(alpha = .14f)).padding(horizontal = 6.dp, vertical = 2.dp))
                        Icon(PIcons.get("download", 2.2f), null, tint = Nn.RedT, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Tab Unduhan di Favorit: antrean aktif + episode tersimpan per anime
// ---------------------------------------------------------------------------------------------------------------------

@Composable
private fun Bar(frac: Float, color: Color) {
    val f by animateFloatAsState(frac.coerceIn(0f, 1f), tween(300), label = "bar")
    Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Nn.S2)) { Box(Modifier.fillMaxWidth(f).height(5.dp).clip(CircleShape).background(color)) }
}

@Composable
private fun RoundAct(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, tint: Color = Nn.Soft, onClick: () -> Unit) =
    Box(Modifier.size(38.dp).clip(CircleShape).background(Nn.S2).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = tint, modifier = Modifier.size(17.dp))
    }

@Composable
internal fun UnduhanPane(state: LazyListState, topPad: Dp) {
    val jobs = Downloads.jobs.toList()
    val all = Downloads.items.toList().filter { it.category != ContentCategory.MATURE.name || MatureMode.show }
    val groups = all.groupBy { it.animeId }.values.map { l -> l.sortedBy { it.episode } }.sortedByDescending { l -> l.maxOf { it.at } }
    var askJob by remember { mutableStateOf<Downloads.Job?>(null) }
    var askItem by remember { mutableStateOf<Downloads.Item?>(null) }
    var askAnime by remember { mutableStateOf<List<Downloads.Item>?>(null) }

    if (jobs.isEmpty() && groups.isEmpty()) {
        Column(Modifier.fillMaxWidth().padding(top = topPad + 50.dp, start = 28.dp, end = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(PIcons.get("download", 1.8f), null, tint = Nn.Mu, modifier = Modifier.size(34.dp))
            Text("Belum ada unduhan.", color = Nn.Soft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("Ketuk ikon unduh di daftar episode atau pemutar untuk menyimpan episode dan menontonnya offline.", color = Nn.Mu, fontSize = 12.5.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        return
    }
    LazyColumn(state = state, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topPad + 4.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (jobs.isNotEmpty()) {
            item(key = "qh") { Text("Sedang mengunduh · ${jobs.size} antrean", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 14.dp)) }
            items(jobs, key = { "j" + it.id }) { j ->
                val shape = RoundedCornerShape(16.dp)
                Row(Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(46.dp).aspectRatio(2f / 2.85f).clip(RoundedCornerShape(8.dp)).background(Nn.S2)) { CoverImage(j.cover, j.title, Modifier.fillMaxSize()) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(j.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Episode ${j.episode} · ${j.resolution} · ${j.server}", fontSize = 12.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Bar(j.fraction, if (j.state == Downloads.St.ERROR) Nn.RedT else if (j.state == Downloads.St.PAUSED) Nn.Mu else Nn.Red)
                        val info = when (j.state) {
                            Downloads.St.QUEUED -> "Menunggu antrean"
                            Downloads.St.RUNNING -> (if (j.total > 0) "${(j.fraction * 100).toInt()}% · ${mbText(j.done)} / ${mbText(j.total)}" else mbText(j.done)) +
                                if (j.speed > 0) " · ${String.format(Locale.US, "%.1f", j.speed / 1048576.0)} MB/s" else ""
                            Downloads.St.PAUSED -> "Dijeda · ${mbText(j.done)}"
                            Downloads.St.ERROR -> "Gagal: ${j.err}"
                        }
                        Text(info, fontSize = 11.5.sp, color = if (j.state == Downloads.St.ERROR) Nn.RedT else Nn.Mu, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    when (j.state) {
                        Downloads.St.RUNNING, Downloads.St.QUEUED -> RoundAct(NnIcons.get("pause", 2.2f), "Jeda") { Downloads.pause(j) }
                        else -> RoundAct(NnIcons.get("play", 2.2f), "Lanjutkan", Nn.Gold) { Downloads.resume(j) }
                    }
                    RoundAct(NnIcons.get("x", 2.2f), "Batalkan", Nn.RedT) { askJob = j }
                }
            }
        }
        if (groups.isNotEmpty()) {
            item(key = "sh") {
                Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Tersimpan di HP", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    Text(mbText(all.sumOf { it.bytes }), fontSize = 13.sp, color = Nn.Mu)
                }
            }
            items(groups, key = { "g" + it.first().animeId }) { l -> SavedGroup(l, onDeleteEp = { askItem = it }, onDeleteAll = { askAnime = l }) }
        }
    }

    askJob?.let { j -> NnAlert(
        onDismissRequest = { askJob = null }, danger = true, title = { Text("Batalkan unduhan?") },
        text = { Text("${j.title} · Episode ${j.episode} akan dihentikan dan file sementaranya dihapus.") },
        confirmButton = { NnTextButton(onClick = { askJob = null; Downloads.cancel(j) }) { Text("Batalkan") } },
        dismissButton = { NnTextButton(onClick = { askJob = null }) { Text("Kembali") } },
    ) }
    askItem?.let { it -> NnAlert(
        onDismissRequest = { askItem = null }, danger = true, title = { Text("Hapus dari HP?") },
        text = { Text("${it.title} · Episode ${it.episode} (${mbText(it.bytes)}) akan dihapus permanen dari penyimpanan HP.") },
        confirmButton = { NnTextButton(onClick = { askItem = null; Downloads.delete(it) }) { Text("Hapus") } },
        dismissButton = { NnTextButton(onClick = { askItem = null }) { Text("Batal") } },
    ) }
    askAnime?.let { l -> NnAlert(
        onDismissRequest = { askAnime = null }, danger = true, title = { Text("Hapus semua episode?") },
        text = { Text("${l.first().title}: ${l.size} episode (${mbText(l.sumOf { it.bytes })}) akan dihapus permanen dari HP.") },
        confirmButton = { NnTextButton(onClick = { askAnime = null; Downloads.deleteAnime(l.first().animeId) }) { Text("Hapus") } },
        dismissButton = { NnTextButton(onClick = { askAnime = null }) { Text("Batal") } },
    ) }
}

/** Satu anime: sampul + judul + daftar episode tersimpan (ketuk = putar offline). */
@Composable
private fun SavedGroup(l: List<Downloads.Item>, onDeleteEp: (Downloads.Item) -> Unit, onDeleteAll: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val first = l.first()
    Column(Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(54.dp).aspectRatio(2f / 2.85f).clip(RoundedCornerShape(10.dp)).background(Nn.S2)) { CoverImage(first.cover, first.title, Modifier.fillMaxSize()) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(first.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${l.size} episode · ${mbText(l.sumOf { it.bytes })}", fontSize = 12.sp, color = Nn.Mu)
            }
            RoundAct(NnIcons.get("trash", 2f), "Hapus semua episode", Nn.RedT, onDeleteAll)
        }
        l.forEach { e ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Nn.S2).clickable { PlayerHost.open(e.toAnime(), e.episode, maxOf(e.episode, l.maxOf { it.episode })) }.padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(NnIcons.get("play", 2.4f), null, tint = Nn.RedT, modifier = Modifier.size(15.dp))
                Column(Modifier.weight(1f)) {
                    Text("Episode ${e.episode}", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx)
                    Text("${e.resolution} · ${e.server} · ${mbText(e.bytes)}", fontSize = 11.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(NnIcons.get("trash", 2f), "Hapus", tint = Nn.Mu, modifier = Modifier.size(32.dp).clip(CircleShape).clickable { onDeleteEp(e) }.padding(7.dp))
            }
        }
    }
}
