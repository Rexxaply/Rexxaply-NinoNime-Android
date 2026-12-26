package com.ninonime.app.ui.screens

import androidx.compose.ui.draw.alpha
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.cover.PosterImage
import com.ninonime.app.ui.cover.COVER_RATIO
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.MatureMode
import com.ninonime.app.data.download.BatchDownload
import com.ninonime.app.data.download.CustomCovers
import com.ninonime.app.data.download.Downloads
import com.ninonime.app.data.download.LocalFolder
import com.ninonime.app.data.download.LocalFolders
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.alqanime.AlqanimeParser
import com.ninonime.app.data.source.alqanime.AlqanimeSource
import com.ninonime.app.data.source.kusonime.KusonimeSource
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
    var picks by remember { mutableStateOf<List<VideoStream>?>(null) }      // null + sheet terbuka = sedang memuat
    var sheet by remember { mutableStateOf(false) }
    var pickErr by remember { mutableStateOf<String?>(null) }
    var askDelete by remember { mutableStateOf(false) }

    fun start(s: VideoStream) {
        val ok = Downloads.enqueue(a, n, info?.key.orEmpty(), s)
        NnToast.show(if (ok) "${com.ninonime.app.data.EpCode.eps(a.category, n)} (${s.quality}) masuk antrean unduhan" else "Episode ini sudah diunduh atau ada di antrean")
    }
    fun onList(list: List<VideoStream>) {
        when {
            list.isEmpty() -> pickErr = "Episode ini belum mendukung unduhan langsung (hanya tersedia server WEB/HLS)."
            list.size == 1 -> { sheet = false; start(list[0]) }      // hanya satu resolusi yang benar-benar ada: langsung unduh yang itu
            else -> picks = list
        }
    }
    fun begin() {
        if (busy || sheet) return
        if (a.category == ContentCategory.MATURE && !MatureMode.show) return
        sheet = true; picks = null; pickErr = null
        // daftar stream sudah ada di memori (episode ini sedang dibuka di pemutar) → pakai langsung tanpa memuat ulang
        val mem = PlayerHost.takeIf { it.anime?.id == a.id && it.episode == n }?.streams?.let { Downloads.candidatesOf(it) }.orEmpty()
        if (mem.isNotEmpty()) { onList(mem); return }
        busy = true
        scope.launch {
            val l = runCatching { Downloads.candidates(a, n, info) }
            busy = false
            if (l.isFailure) pickErr = "Gagal memuat server. Coba lagi." else onList(l.getOrNull().orEmpty())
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

    if (sheet) ResolutionPicker(
        a, n, picks, pickErr,
        suggested = picks?.let { Downloads.suggest(it, com.ninonime.app.data.Supa.prefs().getString("dl_res", "").orEmpty()) },
        onPick = { s ->
            // ingat resolusi pilihan sebagai awal di unduhan berikutnya; stream yang dikirim ke antrean persis yang diketuk
            com.ninonime.app.data.Supa.prefs().edit().putString("dl_res", s.quality).apply()
            sheet = false; picks = null; start(s)
        },
        onDismiss = { sheet = false; picks = null; pickErr = null },
    )
    if (askDelete) NnAlert(
        onDismissRequest = { askDelete = false }, danger = true,
        title = { Text("Hapus unduhan?") },
        text = { Text("${com.ninonime.app.data.EpCode.label(a.category, n)} akan dihapus dari HP. Kamu masih bisa menontonnya online atau mengunduh ulang.") },
        confirmButton = { NnTextButton(onClick = { askDelete = false; item?.let { Downloads.delete(it) } }) { Text("Hapus") } },
        dismissButton = { NnTextButton(onClick = { askDelete = false }) { Text("Batal") } },
    )
}

/** Pilih resolusi (dengan nama server) dari stream Direct yang bisa diunduh. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResolutionPicker(a: Anime, n: Int, list: List<VideoStream>?, error: String?, suggested: VideoStream?, onPick: (VideoStream) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1A1D29), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 18.dp)) {
            Text(if (a.category == com.ninonime.app.data.ContentCategory.DRAMA) "Unduh ${com.ninonime.app.data.EpCode.label(a.category, n)}" else "Unduh episode $n", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
            Text("${a.title} · pilih resolusi", fontSize = 12.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 10.dp))
            if (list == null) {
                Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (error == null) androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), color = Nn.RedT, strokeWidth = 2.dp)
                    Text(error ?: "Mengambil daftar resolusi…", fontSize = 13.5.sp, color = if (error == null) Nn.Soft else Nn.Mu)
                }
                return@Column
            }
            LazyColumn(Modifier.fillMaxWidth().height((list.size * 64 + 8).coerceAtMost(420).dp)) {
                items(list) { s ->
                    val shape = RoundedCornerShape(14.dp)
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable { onPick(s) }.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(s.quality.ifBlank { "Direct" }, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
                            Text(com.ninonime.app.ui.player.serverDisplayName(s.serverName.replace(Regex("""\s+#\d+$"""), "")), fontSize = 12.sp, color = Nn.Mu)
                        }
                        if (s === suggested) Text("Disarankan", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Nn.Ok,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Nn.Ok.copy(alpha = .14f)).padding(horizontal = 6.dp, vertical = 2.dp))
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
// Unduh batch: tombol di Info Anime, tanda pilih di tiap episode, bilah aksi bawah, dan dialog kualitas + server
// ---------------------------------------------------------------------------------------------------------------------

/** Tombol "Unduh Batch" di baris aksi Info Anime. Aktif = mode pilih banyak sedang menyala (ketuk lagi untuk keluar). */
@Composable
fun BatchButton(on: Boolean, modifier: Modifier = Modifier, compact: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    // compact = sebaris dengan tombol Simpan (lebar diatur pemanggil lewat weight); enabled=false = episode belum termuat (tombol tetap tampil, redup)
    Row(
        (if (compact) modifier else modifier.fillMaxWidth()).alpha(if (enabled) 1f else 0.45f).clip(shape)
            .background(if (on) Nn.Red.copy(alpha = .14f) else Nn.S1).border(1.dp, if (on) Nn.RedT.copy(alpha = .5f) else Nn.Line, shape)
            .clickable(enabled = enabled, onClick = onClick).padding(vertical = if (compact) 12.dp else 13.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(PIcons.get("download", 2.2f), null, tint = if (on) Nn.RedT else Nn.Gold, modifier = Modifier.size(18.dp))
        Text(if (on) (if (compact) "  Pilih episode" else "  Mode pilih episode aktif") else "  Unduh Batch", fontSize = if (compact) 13.sp else 14.sp, maxLines = 1, fontWeight = FontWeight.SemiBold, color = if (on) Nn.RedT else Nn.Tx)
    }
}

/** Kotak centang di baris / kotak episode saat mode batch. [skip] = sudah terunduh / di antrean (tidak bisa dipilih). */
@Composable
fun BatchMark(picked: Boolean, skip: Boolean, modifier: Modifier = Modifier) {
    val bg by animateFloatAsState(if (picked || skip) 1f else 0f, tween(160), label = "bm")
    Box(
        modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(if (skip) Nn.Ok.copy(alpha = .25f * bg) else Nn.Red.copy(alpha = bg))
            .border(1.5.dp, if (skip) Nn.Ok else if (picked) Nn.Red else Nn.Mu, RoundedCornerShape(7.dp)),
        contentAlignment = Alignment.Center,
    ) { if (picked || skip) Icon(NnIcons.get("check", 2.8f), null, tint = if (skip) Nn.Ok else Color.White, modifier = Modifier.size(15.dp)) }
}

/** Bilah aksi bawah mode batch: Pilih Semua, Batal, Unduh (N episode). */
@Composable
fun BatchBar(count: Int, allPicked: Boolean, onAll: () -> Unit, onCancel: () -> Unit, onDownload: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp).clip(shape).background(Color(0xF2141B27)).border(1.dp, Nn.Line, shape).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (allPicked) "Lepas Semua" else "Pilih Semua", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Nn.Soft,
                modifier = Modifier.weight(1f).clip(CircleShape).background(Nn.S2).clickable(onClick = onAll).padding(vertical = 11.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Text("Batal", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Nn.Soft,
                modifier = Modifier.weight(1f).clip(CircleShape).background(Nn.S2).clickable(onClick = onCancel).padding(vertical = 11.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        Row(
            Modifier.fillMaxWidth().clip(CircleShape).background(if (count > 0) Nn.Red else Nn.S2).clickable(onClick = { if (count > 0) onDownload() else NnToast.show("Pilih episode dulu") }).padding(vertical = 13.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(PIcons.get("download", 2.2f), null, tint = Color.White, modifier = Modifier.size(17.dp))
            Text("  Unduh ($count episode)", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

private val BATCH_QUALITY = listOf("max" to "Tertinggi", "1080p" to "1080p", "720p" to "720p", "480p" to "480p", "360p" to "360p")
private val BATCH_SERVER = listOf("auto" to "Otomatis", "priority" to "NinoNime 1 → NinoNime 2 → Blogger")

/** Satu dialog: kualitas target + server prioritas. Antrean dibuat tanpa resolve URL; stream dipilih saat giliran tiap episode. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchDialog(a: Anime, picked: List<Pair<Int, String>>, onDismiss: () -> Unit, onStarted: () -> Unit) {
    var q by remember { mutableStateOf("max") }
    var sv by remember { mutableStateOf("auto") }
    @Composable
    fun Opt(label: String, on: Boolean, onClick: () -> Unit) {
        val shape = RoundedCornerShape(14.dp)
        Row(
            Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(shape).background(if (on) Nn.Red.copy(alpha = .16f) else Nn.S1).border(1.dp, if (on) Nn.RedT.copy(alpha = .5f) else Nn.Line, shape)
                .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (on) Nn.RedT else Nn.Tx, modifier = Modifier.weight(1f))
            if (on) Icon(NnIcons.get("check", 2.4f), null, tint = Nn.RedT, modifier = Modifier.size(18.dp))
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1A1D29), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 18.dp)) {
            Text("Unduh ${picked.size} episode", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
            Text("${a.title} · diunduh satu per satu", fontSize = 12.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 8.dp))
            Text("Kualitas target", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nn.Soft, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
            BATCH_QUALITY.forEach { (k, l) -> Opt(l, q == k) { q = k } }
            Text("Server prioritas", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nn.Soft, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
            BATCH_SERVER.forEach { (k, l) -> Opt(l, sv == k) { sv = k } }
            Text("Bila resolusi persis tidak ada, dipilih yang terdekat di bawahnya (atau tertinggi yang tersedia). Episode tanpa server Direct dilewati.",
                fontSize = 11.5.sp, color = Nn.Mu, modifier = Modifier.padding(top = 10.dp))
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp).clip(CircleShape).background(Nn.Red).clickable {
                    val n = Downloads.enqueueBatch(a, picked, q, sv)
                    NnToast.show(if (n > 0) "$n episode masuk antrean unduhan" else "Episode yang dipilih sudah diunduh atau ada di antrean")
                    onStarted()
                }.padding(vertical = 13.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) { Text("Mulai unduh", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White) }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Batch Offline (NinoNime 5 / Alqanime + Kusonime): satu arsip .zip/.rar berisi banyak episode, ekstrak otomatis
// ---------------------------------------------------------------------------------------------------------------------

/** Bagian "Arsip Batch" di Info Anime. Tersembunyi sendiri bila judul tidak punya tautan batch. */
@Composable
fun AlqanimeBatchSection(a: Anime, modifier: Modifier = Modifier) {
    if (a.category == ContentCategory.MATURE) return
    BatchArchiveContent(a, inSheet = false, onStarted = {}, modifier = modifier)
}

/** Lembar pilih resolusi arsip Batch, dipakai saat streaming gagal/kosong di pemutar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlqanimeBatchSheet(a: Anime, onDismiss: () -> Unit) {
    if (a.category == ContentCategory.MATURE) { onDismiss(); return }
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1A1D29), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 18.dp)) {
            BatchArchiveContent(a, inSheet = true, onStarted = onDismiss)
        }
    }
}

@Composable
private fun BatchArchiveContent(a: Anime, inSheet: Boolean, onStarted: () -> Unit, modifier: Modifier = Modifier) {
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
    Column(if (inSheet) modifier.fillMaxWidth() else modifier.fillMaxWidth().clip(card).background(Nn.S1).border(1.dp, Nn.Line, card).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(PIcons.get("download", 2.2f), null, tint = Nn.Gold, modifier = Modifier.size(18.dp))
            Column(Modifier.weight(1f)) {
                Text("Arsip Batch (offline)", fontSize = if (inSheet) 18.sp else 15.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
                Text(if (inSheet) a.title else "Arsip .zip/.rar/.7z atau paket subtitle softsub", fontSize = 12.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        when {
            options == null && err == null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.CircularProgressIndicator(Modifier.size(16.dp), color = Nn.RedT, strokeWidth = 2.dp)
                Text("Memeriksa tautan batch…", fontSize = 12.5.sp, color = Nn.Soft)
            }
            options == null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(err ?: "Tautan batch belum bisa dimuat.", fontSize = 12.5.sp, color = Nn.Mu, modifier = Modifier.weight(1f, fill = false))
                Text("Coba lagi", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.RedT,
                    modifier = Modifier.clickable { retry++ })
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
                                    Modifier.weight(1f).clip(shape).background(bg)
                                        .border(1.dp, line, shape)
                                        .clickable(enabled = !locked) {
                                            val j = BatchDownload.start(a, q, src)
                                            if (j == null) {
                                                NnToast.show("Batch $q sudah tersimpan offline")
                                            } else {
                                                NnToast.show(
                                                    if (j.state == BatchDownload.St.ERROR) j.err.ifBlank { "Batch $q gagal dimulai" }
                                                    else "Batch $q masuk antrean unduhan",
                                                )
                                                onStarted()
                                            }
                                        }.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(q, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                            color = when { downloaded -> Nn.Ok; active -> Nn.RedT; else -> Nn.Tx })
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
                                    if (downloaded) {
                                        Icon(NnIcons.get("check", 2.6f), "Sudah diunduh", tint = Nn.Ok, modifier = Modifier.size(17.dp))
                                    } else {
                                        Icon(PIcons.get("download", 2.2f), null, tint = if (active) Nn.RedT else Nn.Gold, modifier = Modifier.size(17.dp))
                                    }
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    Text("Arsip ZIP/RAR/7Z diunduh di latar belakang lalu diekstrak otomatis (password alqanime.net / kusonime.com bila dikunci) dan masuk Tonton Offline. Paket Subtitle (Softsub) memasangkan .ass/.srt/.vtt ke episode offline sesuai nomor episode.",
                        fontSize = 11.sp, color = Nn.Mu)
                }
                jobs.forEach { j -> BatchJobRow(j) }
            }
        }
    }
}

@Composable
private fun BatchJobRow(j: BatchDownload.Job, showTitle: Boolean = false) {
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
                Text(info, fontSize = 11.5.sp, color = when (j.state) {
                    BatchDownload.St.ERROR -> Nn.RedT
                    BatchDownload.St.DONE -> Nn.Ok
                    else -> Nn.Mu
                }, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            when (j.state) {
                BatchDownload.St.RUNNING, BatchDownload.St.QUEUED -> RoundAct(NnIcons.get("pause", 2.2f), "Jeda batch") { BatchDownload.pause(j) }
                BatchDownload.St.PAUSED, BatchDownload.St.ERROR -> RoundAct(NnIcons.get("play", 2.2f), "Lanjutkan batch", Nn.Gold) { BatchDownload.resume(j) }
                BatchDownload.St.DONE -> RoundAct(NnIcons.get("x", 2.2f), "Tutup pemberitahuan", Nn.Mu) { BatchDownload.cancel(j) }
            }
            if (j.state == BatchDownload.St.RUNNING || j.state == BatchDownload.St.QUEUED || j.state == BatchDownload.St.PAUSED)
                RoundAct(NnIcons.get("x", 2.2f), "Batalkan batch", Nn.RedT) { BatchDownload.cancel(j) }
        }
        if (j.state == BatchDownload.St.RUNNING || j.state == BatchDownload.St.PAUSED) Bar(j.fraction, if (j.state == BatchDownload.St.PAUSED) Nn.Mu else Nn.Red)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UnduhanPane(state: LazyListState, topPad: Dp) {
    val jobs = Downloads.jobs.toList()
    val batchJobs = BatchDownload.jobs.toList()
    val all = Downloads.items.toList().filter { it.category != ContentCategory.MATURE.name || MatureMode.show }
    val groups = all.groupBy { it.animeId }.values.map { l -> l.sortedBy { it.episode } }.sortedByDescending { l -> l.maxOf { it.at } }
    var askJob by remember { mutableStateOf<Downloads.Job?>(null) }
    var askItem by remember { mutableStateOf<Downloads.Item?>(null) }
    var askAnime by remember { mutableStateOf<List<Downloads.Item>?>(null) }
    var askAll by remember { mutableStateOf(false) }
    var coverTarget by remember { mutableStateOf<Downloads.Item?>(null) }

    // Folder Lokal (read-only SAF) & sampul kustom privat di filesDir
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    CustomCovers.ensure(ctx)
    LocalFolders.ensure(ctx)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null && !LocalFolders.add(uri)) NnToast.show("Folder ini tidak bisa diakses. Coba pilih folder lain.")
    }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val target = coverTarget
        if (uri != null && target != null) {
            scope.launch {
                val ok = CustomCovers.setFromUri(ctx, CustomCovers.videoKey(target.animeId), uri)
                coverTarget = null
                NnToast.show(if (ok) "Sampul berhasil diperbarui" else "Gagal memuat gambar sampul")
            }
        }
    }
    LaunchedEffect(LocalFolders.folders.size) { LocalFolders.folders.toList().forEach { LocalFolders.load(it.uri) } }
    var askUnlink by remember { mutableStateOf<LocalFolder?>(null) }

    LazyColumn(state = state, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topPad + 4.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(key = "storage_private") {
            val card = RoundedCornerShape(16.dp)
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp).clip(card).background(Nn.S1).border(1.dp, Nn.Line, card).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(NnIcons.get("lock", 2f), null, tint = Nn.Gold, modifier = Modifier.size(19.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Penyimpanan internal aplikasi", color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    Text("Unduhan video tersimpan aman di dalam aplikasi dan tidak muncul di folder file HP.", color = Nn.Mu, fontSize = 11.5.sp)
                }
            }
        }
        item(key = "lfh") {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Folder Lokal", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                if (LocalFolders.folders.isNotEmpty()) RoundAct(NnIcons.get("refresh", 2.2f), "Muat ulang folder") { LocalFolders.reloadAll() }
                Text("Tambah Folder", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                    modifier = Modifier.clip(CircleShape).background(Nn.Red).clickable { picker.launch(null) }.padding(horizontal = 14.dp, vertical = 9.dp))
            }
        }
        if (LocalFolders.folders.isEmpty()) item(key = "lfe") {
            Text("Putar video di Penyimpanan Internal atau SD Card dengan pemutar NinoNime (subtitle, gestur, lanjut otomatis). Folder tidak disalin, dan melepasnya tidak menghapus file.",
                fontSize = 12.5.sp, color = Nn.Mu)
        }
        LocalFolders.folders.toList().forEach { f ->
            val closed = f.uri in LocalFolders.collapsed
            val scan = LocalFolders.scans[f.uri]
            item(key = "lf" + f.uri) {
                val shape = RoundedCornerShape(16.dp)
                Row(
                    Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape)
                        .clickable { if (closed) LocalFolders.collapsed.remove(f.uri) else LocalFolders.collapsed.add(f.uri) }.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(f.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(when { scan == null -> "Memindai…"; !scan.ok -> "Folder tidak bisa diakses lagi"; else -> "${scan.count} video" }, fontSize = 12.sp, color = if (scan != null && !scan.ok) Nn.RedT else Nn.Mu)
                    }
                    Icon(NnIcons.get("down", 2.2f), if (closed) "Tampilkan video" else "Sembunyikan video", tint = Nn.Mu, modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = if (closed) 0f else 180f })
                    RoundAct(NnIcons.get("x", 2.2f), "Lepas folder", Nn.RedT) { askUnlink = f }
                }
            }
            if (!closed && scan != null && scan.ok) {
                if (scan.count == 0) item(key = "lz" + f.uri) { Text("Tidak ada video (mp4, mkv, webm, mov, avi, m4v) di folder ini.", fontSize = 12.5.sp, color = Nn.Mu, modifier = Modifier.padding(horizontal = 4.dp)) }
                scan.dirs.forEach { d ->
                    if (d.rel.isNotEmpty()) item(key = "ld" + f.uri + "|" + d.rel) {
                        Text(d.rel, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Nn.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
                    }
                    items(d.videos.size, key = { i -> "lv${d.videos[i].uri}_$i" }) { i ->
                        val v = d.videos[i]
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Nn.S2).clickable { PlayerHost.openLocal(d.videos, i) }.padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(NnIcons.get("play", 2.4f), null, tint = Nn.RedT, modifier = Modifier.size(15.dp))
                            Column(Modifier.weight(1f)) {
                                Text(v.title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (v.size > 0) Text(mbText(v.size), fontSize = 11.5.sp, color = Nn.Mu)
                            }
                        }
                    }
                }
            }
        }
        if (jobs.isEmpty() && batchJobs.isEmpty() && groups.isEmpty()) item(key = "empty") {
            Column(Modifier.fillMaxWidth().padding(top = 28.dp, start = 12.dp, end = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(PIcons.get("download", 1.8f), null, tint = Nn.Mu, modifier = Modifier.size(34.dp))
                Text("Belum ada unduhan.", color = Nn.Soft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("Ketuk ikon unduh di daftar episode atau pemutar untuk menyimpan episode dan menontonnya offline.", color = Nn.Mu, fontSize = 12.5.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        if (jobs.isNotEmpty()) {
            item(key = "qh") {
                Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Sedang mengunduh · ${jobs.size} antrean", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    val anyActive = jobs.any { it.state == Downloads.St.RUNNING || it.state == Downloads.St.QUEUED }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (anyActive) "Jeda Semua" else "Lanjutkan Semua", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Soft,
                            modifier = Modifier.clip(CircleShape).background(Nn.S1).border(1.dp, Nn.Line, CircleShape).clickable { if (anyActive) Downloads.pauseAll() else Downloads.resumeAll() }.padding(horizontal = 14.dp, vertical = 8.dp))
                        Text("Batal Semua", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.RedT,
                            modifier = Modifier.clip(CircleShape).background(Nn.S1).border(1.dp, Nn.RedT.copy(alpha = .5f), CircleShape).clickable { askAll = true }.padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                }
            }
            items(jobs.size, key = { i -> "j${jobs[i].id}_$i" }) { idx ->
                val j = jobs[idx]
                val shape = RoundedCornerShape(16.dp)
                val jobCover = CustomCovers.coverOf(CustomCovers.videoKey(j.animeId), j.cover)
                Row(Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(46.dp).aspectRatio(COVER_RATIO).clip(RoundedCornerShape(8.dp)).background(Nn.S2)) { PosterImage(jobCover, j.title, Modifier.fillMaxSize()) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(j.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(com.ninonime.app.data.EpCode.label(j.category, j.episode) + (if (j.server.isNotEmpty()) " · ${j.resolution} · ${com.ninonime.app.ui.player.serverDisplayName(j.server)}" else " · ${j.resolution}"), fontSize = 12.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
        if (batchJobs.isNotEmpty()) {
            item(key = "bqh") {
                Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Batch Offline", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    if (batchJobs.any { it.state == BatchDownload.St.DONE || it.state == BatchDownload.St.ERROR })
                        Text("Bersihkan", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Soft,
                            modifier = Modifier.clip(CircleShape).background(Nn.S1).border(1.dp, Nn.Line, CircleShape)
                                .clickable { BatchDownload.removeFinished() }.padding(horizontal = 14.dp, vertical = 8.dp))
                }
            }
            items(batchJobs.size, key = { i -> "bj${batchJobs[i].id}_$i" }) { idx ->
                val j = batchJobs[idx]
                val shape = RoundedCornerShape(16.dp)
                Column(Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val jobCover = CustomCovers.coverOf(CustomCovers.videoKey(j.animeId), j.cover)
                        Box(Modifier.width(46.dp).aspectRatio(COVER_RATIO).clip(RoundedCornerShape(8.dp)).background(Nn.S2)) { PosterImage(jobCover, j.title, Modifier.fillMaxSize()) }
                        Text(j.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    }
                    BatchJobRow(j)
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
            items(groups.size, key = { i -> "g${groups[i].first().animeId}_$i" }) { idx ->
                val l = groups[idx]
                SavedGroup(
                    l,
                    onEditCover = { coverTarget = l.first() },
                    onDeleteEp = { askItem = it },
                    onDeleteAll = { askAnime = l },
                )
            }
        }
    }

    coverTarget?.let { target ->
        val cKey = CustomCovers.videoKey(target.animeId)
        val hasCustom = CustomCovers.hasCustom(cKey)
        val previewUrl = CustomCovers.coverOf(cKey, target.cover)
        ModalBottomSheet(
            onDismissRequest = { coverTarget = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF1A1D29),
            scrimColor = Color(0x9E03050A),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.width(58.dp).aspectRatio(COVER_RATIO).clip(RoundedCornerShape(10.dp)).background(Nn.S2)) {
                        PosterImage(previewUrl, target.title, Modifier.fillMaxSize())
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Atur sampul", color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(target.title, color = Nn.Soft, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                        Text(
                            if (hasCustom) "Memakai sampul kustom dari galeri" else "Memakai sampul bawaan",
                            color = Nn.Mu,
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp)).background(Nn.Red)
                        .clickable { coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(NnIcons.get("image", 2f), null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text("  Pilih gambar dari galeri", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                if (hasCustom) {
                    Row(
                        Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S2).border(1.dp, Nn.Line, RoundedCornerShape(14.dp))
                            .clickable {
                                CustomCovers.reset(ctx, cKey)
                                coverTarget = null
                                NnToast.show("Dikembalikan ke sampul bawaan")
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(NnIcons.get("restore", 2f), null, tint = Nn.Gold, modifier = Modifier.size(17.dp))
                        Text("  Reset ke sampul bawaan", color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    askUnlink?.let { f -> NnAlert(
        onDismissRequest = { askUnlink = null }, title = { Text("Lepas folder?") },
        text = { Text("\"${f.name}\" hanya dilepas dari daftar Folder Lokal. File video asli di HP tidak dihapus.") },
        confirmButton = { NnTextButton(onClick = { askUnlink = null; LocalFolders.remove(f.uri) }) { Text("Lepas") } },
        dismissButton = { NnTextButton(onClick = { askUnlink = null }) { Text("Batal") } },
    ) }
    if (askAll) NnAlert(
        onDismissRequest = { askAll = false }, danger = true, title = { Text("Batalkan semua unduhan?") },
        text = { Text("${jobs.size} antrean dihentikan dan file sementaranya dihapus. Episode yang sudah selesai tetap tersimpan.") },
        confirmButton = { NnTextButton(onClick = { askAll = false; Downloads.cancelAll() }) { Text("Batalkan semua") } },
        dismissButton = { NnTextButton(onClick = { askAll = false }) { Text("Kembali") } },
    )
    askJob?.let { j -> NnAlert(
        onDismissRequest = { askJob = null }, danger = true, title = { Text("Batalkan unduhan?") },
        text = { Text("${j.title} · ${com.ninonime.app.data.EpCode.label(j.category, j.episode)} akan dihentikan dan file sementaranya dihapus.") },
        confirmButton = { NnTextButton(onClick = { askJob = null; Downloads.cancel(j) }) { Text("Batalkan") } },
        dismissButton = { NnTextButton(onClick = { askJob = null }) { Text("Kembali") } },
    ) }
    askItem?.let { it -> NnAlert(
        onDismissRequest = { askItem = null }, danger = true, title = { Text("Hapus dari HP?") },
        text = { Text("${it.title} · ${com.ninonime.app.data.EpCode.label(it.category, it.episode)} (${mbText(it.bytes)}) akan dihapus permanen dari penyimpanan HP.") },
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
private fun SavedGroup(
    l: List<Downloads.Item>,
    onEditCover: () -> Unit,
    onDeleteEp: (Downloads.Item) -> Unit,
    onDeleteAll: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val first = l.first()
    val shownCover = CustomCovers.coverOf(CustomCovers.videoKey(first.animeId), first.cover)
    // ketuk judul: daftar episode disembunyikan; ketuk lagi: ditampilkan (diingat per anime)
    var hidden by androidx.compose.runtime.saveable.rememberSaveable(first.animeId) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).padding(10.dp)) {
        Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable { hidden = !hidden }, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(54.dp).aspectRatio(COVER_RATIO).clip(RoundedCornerShape(10.dp)).background(Nn.S2).clickable(onClick = onEditCover)) {
                PosterImage(shownCover, first.title, Modifier.fillMaxSize())
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(first.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${l.size} episode · ${mbText(l.sumOf { it.bytes })}", fontSize = 12.sp, color = Nn.Mu)
            }
            Icon(
                NnIcons.get("down", 2.2f), if (hidden) "Tampilkan episode" else "Sembunyikan episode", tint = Nn.Mu,
                modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = if (hidden) 0f else 180f },
            )
            RoundAct(NnIcons.get("image", 2f), "Atur sampul", Nn.Soft, onEditCover)
            RoundAct(NnIcons.get("trash", 2f), "Hapus semua episode", Nn.RedT, onDeleteAll)
        }
        androidx.compose.animation.AnimatedVisibility(
            !hidden, enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut(),
        ) { Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { l.forEach { e ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Nn.S2).clickable { PlayerHost.open(e.toAnime(), e.episode, maxOf(e.episode, l.maxOf { it.episode })) }.padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(NnIcons.get("play", 2.4f), null, tint = Nn.RedT, modifier = Modifier.size(15.dp))
                Column(Modifier.weight(1f)) {
                    Text(com.ninonime.app.data.EpCode.label(e.category, e.episode), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx)
                    Text("${e.resolution} · ${com.ninonime.app.ui.player.serverDisplayName(e.server)} · ${mbText(e.bytes)}", fontSize = 11.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (Downloads.needsSubs(e)) {
                    val busy = Downloads.subKey(e) in Downloads.subBusy
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).border(1.dp, Nn.Line, RoundedCornerShape(50))
                            .clickable(enabled = !busy) {
                                scope.launch {
                                    NnToast.show(when (val r = Downloads.fetchSubtitles(e)) {
                                        is Downloads.SubResult.Ok -> "Subtitle berhasil diunduh"
                                        Downloads.SubResult.NoSub -> "Episode ini tidak memiliki subtitle eksternal"
                                        is Downloads.SubResult.Fail -> r.msg.ifEmpty { return@launch }
                                    })
                                }
                            }.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (busy) androidx.compose.material3.CircularProgressIndicator(Modifier.size(12.dp), color = Nn.RedT, strokeWidth = 1.5.dp)
                        Text(if (busy) "Mengunduh…" else "Unduh Sub", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (busy) Nn.Mu else Nn.Soft)
                    }
                }
                Icon(NnIcons.get("trash", 2f), "Hapus", tint = Nn.Mu, modifier = Modifier.size(32.dp).clip(CircleShape).clickable { onDeleteEp(e) }.padding(7.dp))
            }
        } } }
    }
}
