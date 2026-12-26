package com.ninonime.app.ui.download

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.download.BatchDownload
import com.ninonime.app.data.download.DlText
import com.ninonime.app.data.download.Downloads
import com.ninonime.app.ui.theme.NnIcons

/** Tampilan daftar unduhan dan kartu arsip batch, dipakai HP dan PC apa adanya. */

internal class DlAct(val icon: String, val desc: String, val tint: Color = DlInk.Soft, val onClick: () -> Unit)

/** Isi baris progres: kiri = persentase dan kecepatan (atau keadaannya), kanan = ukuran. [problem] menggantikan keduanya. */
internal class DlLine(val fraction: Float, val strong: String, val soft: String, val size: String, val tone: Color, val problem: String = "")

internal fun lineOf(j: Downloads.Job): DlLine {
    val size = if (j.done > 0 || j.total > 0) DlText.progress(j.done, j.total) else ""
    val pct = if (j.total > 0) DlText.percent(j.fraction) else ""
    return when (j.state) {
        Downloads.St.QUEUED -> DlLine(j.fraction, "Menunggu giliran", "", if (j.done > 0) size else "", DlInk.Mu)
        Downloads.St.RUNNING -> DlLine(j.fraction, pct.ifEmpty { "Menyiapkan…" }, DlText.speed(j.speed), size, DlInk.Red)
        Downloads.St.PAUSED -> DlLine(j.fraction, "Dijeda", pct, size, DlInk.Mu)
        Downloads.St.ERROR -> DlLine(j.fraction, "", "", "", DlInk.RedT, "Gagal: " + j.err.ifBlank { "coba lagi" })
    }
}

internal fun lineOf(j: BatchDownload.Job): DlLine {
    val known = j.total > 0
    val pct = if (known) DlText.percent(j.fraction) else ""
    return when (j.state) {
        BatchDownload.St.QUEUED -> DlLine(0f, "Menunggu giliran", "", "", DlInk.Mu)
        BatchDownload.St.RUNNING -> {
            // selama mengunduh yang penting angkanya; tahap lain (mengambil tautan, mengekstrak) disebut namanya
            val stage = j.statusText.takeUnless { it.startsWith("Mengunduh") }.orEmpty()
            if (stage.isEmpty()) DlLine(j.fraction, pct.ifEmpty { "Menyiapkan…" }, DlText.speed(j.speed), if (known) DlText.progress(j.done, j.total) else "", DlInk.Red)
            else DlLine(j.fraction, stage, pct, "", DlInk.Gold)
        }
        BatchDownload.St.PAUSED -> DlLine(j.fraction, "Dijeda", pct, if (known) DlText.progress(j.done, j.total) else "", DlInk.Mu)
        BatchDownload.St.DONE -> DlLine(1f, "", "", "", DlInk.Ok, j.note.ifBlank { "Selesai" })
        BatchDownload.St.ERROR -> DlLine(j.fraction, "", "", "", DlInk.RedT, "Gagal: " + j.err.ifBlank { "coba lagi" })
    }
}

internal fun actsOf(j: BatchDownload.Job): List<DlAct> = when (j.state) {
    BatchDownload.St.RUNNING, BatchDownload.St.QUEUED -> listOf(DlAct("pause", "Jeda") { BatchDownload.pause(j) }, DlAct("x", "Batalkan", DlInk.RedT) { BatchDownload.cancel(j) })
    BatchDownload.St.PAUSED, BatchDownload.St.ERROR -> listOf(DlAct("play", "Lanjutkan", DlInk.Gold) { BatchDownload.resume(j) }, DlAct("x", "Batalkan", DlInk.RedT) { BatchDownload.cancel(j) })
    BatchDownload.St.DONE -> listOf(DlAct("x", "Hapus dari daftar") { BatchDownload.cancel(j) })
}

/** Satu unduhan di daftar. [cover] null = baris ringkas di dalam kartu lain. */
@Composable
internal fun DlRow(title: String, detail: String, line: DlLine, acts: List<DlAct>, modifier: Modifier = Modifier, cover: (@Composable (Modifier) -> Unit)? = null) {
    val shape = RoundedCornerShape(if (cover == null) 14.dp else 18.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(if (cover == null) DlInk.S2 else DlInk.S1).then(if (cover == null) Modifier else Modifier.border(1.dp, DlInk.Line, shape)).padding(12.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            cover?.invoke(Modifier.size(40.dp, 60.dp).clip(RoundedCornerShape(9.dp)))
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(title, color = DlInk.Tx, fontSize = 14.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = if (detail.isEmpty()) 2 else 1, overflow = TextOverflow.Ellipsis)
                if (detail.isNotEmpty()) Text(detail, color = DlInk.Mu, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { acts.forEach { DlRound(it) } }
        }
        if (line.problem.isEmpty()) DlBar(line.fraction, line.tone)
        if (line.problem.isNotEmpty()) Text(line.problem, color = line.tone, fontSize = 12.sp, lineHeight = 17.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        else Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Num(line.strong, 12.5.sp, FontWeight.Bold, DlInk.Tx)
            Box(Modifier.weight(1f)) { Num(line.soft, 12.sp, FontWeight.Medium, DlInk.Mu) }
            Num(line.size, 12.sp, FontWeight.Medium, DlInk.Mu)
        }
    }
}

@Composable
internal fun DlBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(420), label = "dlBar")
    Box(modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = .09f))) { Box(Modifier.fillMaxHeight().fillMaxWidth(f).clip(CircleShape).background(color)) }
}

@Composable
private fun DlRound(a: DlAct) =
    Box(Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = .07f)).clickable(onClickLabel = a.desc, onClick = a.onClick), Alignment.Center) {
        Icon(NnIcons.get(a.icon, 2.2f), a.desc, Modifier.size(16.dp), a.tint)
    }

/** Kepala kartu arsip batch. */
@Composable
internal fun BatchHead(title: String, caption: String, big: Boolean, icon: @Composable () -> Unit, trailing: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(DlInk.Gold.copy(alpha = .13f)), Alignment.Center) { icon() }
        Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
            Text(title, color = DlInk.Tx, fontSize = if (big) 18.sp else 15.5.sp, fontWeight = FontWeight.Bold)
            Text(caption, color = DlInk.Mu, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }

/** Pilihan arsip: dua kolom di HP, sampai empat di layar lebar. Yang sudah diunduh terkunci dengan centang hijau sampai berkasnya dihapus. */
@Composable
internal fun BatchChips(options: List<Pair<String, String>>, job: (String) -> BatchDownload.Job?, saved: (String) -> Boolean, icon: @Composable (Color) -> Unit, onPick: (String, String) -> Unit) =
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cols = (maxWidth / 168.dp).toInt().coerceIn(2, 4)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.chunked(cols).forEach { row ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                    row.forEach { (q, src) -> BatchChip(q, src, job(q), saved(q), icon, Modifier.weight(1f)) { onPick(q, src) } }
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }

@Composable
private fun BatchChip(q: String, source: String, job: BatchDownload.Job?, saved: Boolean, icon: @Composable (Color) -> Unit, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val tone = when { saved -> DlInk.Ok; job != null -> DlInk.RedT; else -> null }
    val back by animateColorAsState(tone?.copy(alpha = .11f) ?: DlInk.S2, tween(260), label = "chip")
    val edge by animateColorAsState(tone?.copy(alpha = .38f) ?: DlInk.Line, tween(260), label = "chipEdge")
    Row(
        modifier.heightIn(min = 54.dp).clip(shape).background(back).border(1.dp, edge, shape)
            .clickable(enabled = tone == null, onClickLabel = "Unduh $q", onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
            Text(q, color = DlInk.Tx, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    saved -> "Sudah diunduh"
                    job?.state == BatchDownload.St.PAUSED -> "Dijeda"
                    job?.state == BatchDownload.St.QUEUED -> "Menunggu giliran"
                    job != null -> "Sedang diunduh"
                    else -> source
                },
                color = tone ?: DlInk.Mu, fontSize = 11.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        when {
            saved -> Box(Modifier.size(22.dp).clip(CircleShape).background(DlInk.Ok), Alignment.Center) { Icon(NnIcons.get("check", 3f), null, Modifier.size(13.dp), Color(0xFF0B1018)) }
            job?.state == BatchDownload.St.RUNNING -> CircularProgressIndicator(Modifier.size(18.dp), DlInk.RedT, 2.dp)
            else -> icon(tone ?: DlInk.Gold)
        }
    }
}
