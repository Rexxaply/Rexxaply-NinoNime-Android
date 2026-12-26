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
import com.ninonime.app.data.download.DlText
import com.ninonime.app.data.download.DownloadPop
import com.ninonime.app.data.source.alqanime.AlqanimeParser
import com.ninonime.app.data.source.alqanime.AlqanimeSource
import com.ninonime.app.data.source.kusonime.KusonimeSource
import com.ninonime.app.ui.download.BatchChips
import com.ninonime.app.ui.download.BatchHead
import com.ninonime.app.ui.download.DlRow
import com.ninonime.app.ui.download.actsOf
import com.ninonime.app.ui.download.lineOf
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.Toasts
import java.util.Locale

/** Ukuran berkas ringkas; sama dengan `mbText` di HP. */
internal fun mbText(b: Long): String = DlText.size(b)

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
                .fold({ it to null }, { emptyList<String>() to (it.message ?: "Arsip dari NinoNime 5 gagal dimuat.") })
        } else emptyList<String>() to null
        val kusResult: Pair<List<String>, String?> =
            runCatching { KusonimeSource.batchQualities(a) }
                .fold({ it to null }, { emptyList<String>() to (it.message ?: "Arsip dari Kusonime gagal dimuat.") })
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
    val card = RoundedCornerShape(18.dp)
    Column(
        if (inSheet) modifier.fillMaxWidth()
        else modifier.fillMaxWidth().clip(card).background(Nn.S1).border(1.dp, Nn.Line, card).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BatchHead("Arsip Batch", if (inSheet) a.title else "Banyak episode dalam satu unduhan", inSheet, { Ic("download", null, 18.dp, Nn.Gold) }) { if (onClose != null) IconBtn("x", "Tutup", size = 38.dp, onClick = onClose) }
        val list = options
        when {
            list == null && err == null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(Modifier.size(16.dp), color = Nn.RedT, strokeWidth = 2.dp)
                Text("Mencari arsip…", fontSize = 12.5.sp, color = Nn.Soft)
            }
            list == null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(err ?: "Arsip belum bisa dimuat.", fontSize = 12.5.sp, color = Nn.Mu, modifier = Modifier.weight(1f, fill = false))
                Text("Coba lagi", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.RedT, modifier = Modifier.clip(CircleShape).clickable { retry++ }.padding(horizontal = 10.dp, vertical = 6.dp))
            }
            list.isEmpty() && jobs.isEmpty() -> Text("Judul ini belum punya arsip batch.", fontSize = 12.5.sp, color = Nn.Mu)
            else -> {
                if (list.isNotEmpty()) {
                    BatchChips(
                        list.map { (q, src) -> q to if (src == BatchDownload.BATCH_KUSONIME) "Kusonime" else "NinoNime 5" },
                        job = { BatchDownload.activeJob(a.id, it) }, saved = { BatchDownload.isDownloaded(a, it) }, icon = { Ic("download", null, 17.dp, it) },
                    ) { q, _ ->
                        val j = BatchDownload.start(a, q, list.first { it.first == q }.second)
                        when {
                            j == null -> Toasts.show("Batch $q sudah tersimpan")
                            j.state == BatchDownload.St.ERROR -> Toasts.show(j.err.ifBlank { "Batch $q gagal dimulai" })
                            !DownloadPop.speaks -> Toasts.show("Batch $q masuk antrean")
                        }
                        if (j != null) onStarted()
                    }
                    Text("Arsipnya dibuka otomatis, lalu episodenya muncul di Unduhan. Paket subtitle dipasangkan ke episode yang sudah tersimpan.", fontSize = 12.sp, lineHeight = 17.sp, color = Nn.Mu)
                }
                jobs.forEach { j -> DlRow("Batch ${j.quality}", "", lineOf(j), actsOf(j)) }
            }
        }
    }
}

@Composable
internal fun RoundAct(icon: String, desc: String, tint: Color = Nn.Soft, onClick: () -> Unit) =
    Box(Modifier.size(38.dp).clip(CircleShape).background(Nn.S2).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Ic(icon, desc, 17.dp, tint)
    }
