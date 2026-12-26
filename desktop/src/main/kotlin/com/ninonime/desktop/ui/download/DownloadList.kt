package com.ninonime.desktop.ui.download

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.MatureMode
import com.ninonime.app.data.download.BatchDownload
import com.ninonime.app.data.download.DlText
import com.ninonime.app.data.download.Downloads
import com.ninonime.app.ui.download.DlAct
import com.ninonime.app.ui.download.DlRow
import com.ninonime.app.ui.download.actsOf
import com.ninonime.app.ui.download.lineOf
import com.ninonime.app.ui.player.serverDisplayName
import com.ninonime.desktop.player.Player
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ask
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.Notice
import com.ninonime.desktop.ui.common.SettingGroup
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.ui.common.press
import kotlinx.coroutines.launch

/** Yang sedang ditanyakan sebelum dihapus atau dibatalkan. [Asks] digambar di atas halaman, di luar isi yang tergulir. */
class DownloadAsks {
    var job by mutableStateOf<Downloads.Job?>(null)
    var item by mutableStateOf<Downloads.Item?>(null)
    var anime by mutableStateOf<List<Downloads.Item>?>(null)
    var all by mutableStateOf(false)

    @Composable
    fun Asks() {
        if (all) Ask("Batalkan semua unduhan?", "${Downloads.jobs.size} antrean dihentikan dan file sementaranya dihapus. Episode yang sudah selesai tetap tersimpan.", "Batalkan semua", { all = false }) {
            all = false; Downloads.cancelAll()
        }
        job?.let { j -> Ask("Batalkan unduhan?", "${j.title} · ${EpCode.label(j.category, j.episode)} akan dihentikan dan file sementaranya dihapus.", "Batalkan", { job = null }) {
            job = null; Downloads.cancel(j)
        } }
        item?.let { e -> Ask("Hapus episode?", "${e.title} · ${EpCode.label(e.category, e.episode)} (${mbText(e.bytes)}) akan dihapus dari PC.", "Hapus", { item = null }) {
            item = null; Downloads.delete(e)
        } }
        anime?.let { l -> Ask("Hapus semua episode?", "${l.first().title}: ${l.size} episode (${mbText(l.sumOf { it.bytes })}) akan dihapus dari PC.", "Hapus", { anime = null }) {
            anime = null; Downloads.deleteAnime(l.first().animeId)
        } }
    }
}

/** Isi daftar unduhan: antrean aktif, arsip batch, dan episode tersimpan (klik = putar tanpa internet). Dipakai di Akun dan di Favorit. [find] = saring menurut judul. */
@Composable
fun DownloadList(asks: DownloadAsks, find: String = "") {
    val scope = rememberCoroutineScope()
    fun fits(title: String) = find.isBlank() || title.contains(find.trim(), true)
    val jobs = Downloads.jobs.toList().filter { fits(it.title) }
    val batchJobs = BatchDownload.jobs.toList().filter { fits(it.title) }
    val all = Downloads.items.toList().filter { fits(it.title) && (it.category != ContentCategory.MATURE.name || MatureMode.show) }
    val groups = all.groupBy { it.animeId }.values.map { l -> l.sortedBy { it.episode } }.sortedByDescending { l -> l.maxOf { it.at } }

    if (jobs.isEmpty() && batchJobs.isEmpty() && groups.isEmpty()) {
        if (find.isNotBlank()) Notice("Tidak ada yang cocok dengan \"${find.trim()}\"", "Coba sebagian judulnya saja.", icon = "search") else
        Column(Modifier.fillMaxWidth().padding(top = 28.dp, start = 12.dp, end = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Ic("download", null, 34.dp, Nn.Mu)
            Text("Belum ada unduhan", color = Nn.Soft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Pilih Arsip Batch di halaman Info anime, lalu episodenya bisa ditonton dari sini tanpa internet.",
                color = Nn.Mu, fontSize = 12.5.sp, textAlign = TextAlign.Center,
            )
        }
    }
    if (jobs.isNotEmpty()) {
        val anyActive = jobs.any { it.state == Downloads.St.RUNNING || it.state == Downloads.St.QUEUED }
        Head("Antrean · ${jobs.size}") {
            // tombol untuk semua antrean disembunyikan selama daftarnya disaring, supaya yang tidak terlihat tidak ikut terkena
            if (find.isBlank()) {
                ActionChip(if (anyActive) "Jeda semua" else "Lanjutkan semua") { if (anyActive) Downloads.pauseAll() else Downloads.resumeAll() }
                ActionChip("Batalkan semua", Nn.RedT, Nn.RedT.copy(alpha = .5f)) { asks.all = true }
            }
        }
        jobs.forEach { j ->
            val running = j.state == Downloads.St.RUNNING || j.state == Downloads.St.QUEUED
            DlRow(
                j.title, DlText.line(EpCode.label(j.category, j.episode), j.resolution, if (j.server.isEmpty()) "" else serverDisplayName(j.server)), lineOf(j),
                listOf(
                    if (running) DlAct("pause", "Jeda") { Downloads.pause(j) } else DlAct("play", "Lanjutkan", Nn.Gold) { Downloads.resume(j) },
                    DlAct("x", "Batalkan", Nn.RedT) { asks.job = j },
                ),
            ) { Cover(j.cover, null, 40f, it) }
        }
    }
    if (batchJobs.isNotEmpty()) {
        Head("Arsip batch") {
            if (batchJobs.any { it.state == BatchDownload.St.DONE || it.state == BatchDownload.St.ERROR }) ActionChip("Bersihkan yang selesai") { BatchDownload.removeFinished() }
        }
        batchJobs.forEach { j -> DlRow(j.title, "Batch ${j.quality}", lineOf(j), actsOf(j)) { Cover(j.cover, null, 40f, it) } }
    }
    if (groups.isNotEmpty()) {
        SettingGroup("Tersimpan di PC · ${mbText(all.sumOf { it.bytes })}") {
            groups.forEach { l ->
                SavedGroup(
                    l,
                    onDeleteEp = { asks.item = it },
                    onDeleteAll = { asks.anime = l },
                    onSub = { e ->
                        scope.launch {
                            Toasts.show(when (val r = Downloads.fetchSubtitles(e)) {
                                is Downloads.SubResult.Ok -> "Subtitle berhasil diunduh"
                                Downloads.SubResult.NoSub -> "Episode ini tidak punya subtitle terpisah"
                                is Downloads.SubResult.Fail -> r.msg.ifEmpty { "Gagal mengambil subtitle" }
                            })
                        }
                    },
                )
            }
        }
    }
}

/** Judul bagian dengan tombolnya di kanan. */
@Composable
private fun Head(title: String, actions: @Composable () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Text(title, Modifier.weight(1f).padding(start = 4.dp), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Nn.Mu)
    actions()
}

/** Satu judul tersimpan: sampul + judul + daftar episode (klik = putar offline). */
@Composable
private fun SavedGroup(
    l: List<Downloads.Item>,
    onDeleteEp: (Downloads.Item) -> Unit,
    onDeleteAll: () -> Unit,
    onSub: (Downloads.Item) -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val first = l.first()
    var hidden by rememberSaveable(first.animeId) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(4.dp).clip(shape).background(Nn.S2).padding(10.dp)) {
        Row(
            Modifier.clip(RoundedCornerShape(12.dp)).clickable { hidden = !hidden },
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(54.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).background(Nn.S1)) {
                Cover(first.cover, first.title, 54f, Modifier.fillMaxSize())
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(first.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${l.size} episode · ${mbText(l.sumOf { it.bytes })}", fontSize = 12.sp, color = Nn.Mu)
            }
            Ic("down", if (hidden) "Tampilkan episode" else "Sembunyikan episode", 20.dp, Nn.Mu, Modifier.rotate(if (hidden) 0f else 180f))
            RoundAct("trash", "Hapus semua episode", Nn.RedT, onDeleteAll)
        }
        AnimatedVisibility(!hidden, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                l.forEach { e ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Nn.S1).clickable { Player.watch(e.toAnime(), e.episode) }.padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Ic("play", null, 15.dp, Nn.RedT)
                        Column(Modifier.weight(1f)) {
                            Text(EpCode.label(e.category, e.episode), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx)
                            Text(
                                "${e.resolution} · ${serverDisplayName(e.server)} · ${mbText(e.bytes)}",
                                fontSize = 11.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (Downloads.needsSubs(e)) {
                            val busy = Downloads.subKey(e) in Downloads.subBusy
                            ActionChip(if (busy) "Mengunduh…" else "Unduh Sub", Nn.Soft, enabled = !busy) { onSub(e) }
                        }
                        RoundAct("trash", "Hapus", Nn.Mu) { onDeleteEp(e) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionChip(text: String, tint: Color = Nn.Soft, border: Color = Nn.Line, enabled: Boolean = true, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Box(
        Modifier.height(34.dp).press(src, CircleShape, enabled, onClick = onClick).background(Nn.S1).border(1.dp, border, CircleShape).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (enabled) tint else Nn.Mu.copy(alpha = .5f), maxLines = 1)
    }
}
