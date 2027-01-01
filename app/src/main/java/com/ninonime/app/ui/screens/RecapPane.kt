package com.ninonime.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Exp
import com.ninonime.app.data.Flashbacks
import com.ninonime.app.data.RecapDuels
import com.ninonime.app.data.RecapSync
import com.ninonime.app.ui.common.MonthBar
import java.time.YearMonth
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

/**
 * Halaman Rekap tontonan (dibuka dari Level & Rank, seperti Rekap bacaan di Ninokuu): pilih periode, lihat kartu rekap,
 * lalu bagikan atau simpan sebagai gambar 9:16 yang pas untuk story.
 */
@Composable
internal fun RecapPage(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val want = remember { Flashbacks.wanted.also { Flashbacks.wanted = null } }
    var period by remember { mutableStateOf(if (want != null) "month" else "week") }
    val thisMonth = remember { YearMonth.now(RecapSync.WIB) }
    var month by remember { mutableStateOf(want ?: thisMonth) }
    var versus by remember { mutableStateOf(false) }
    val past = month.takeIf { period == "month" && it != thisMonth }
    val key = past?.toString() ?: period
    var data by remember { mutableStateOf<Map<String, Exp.Recap?>>(emptyMap()) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    val layer = rememberGraphicsLayer()
    LaunchedEffect(key, tick) {
        if (key !in data) runCatching { if (past != null) Exp.recapMonth(past) else Exp.recap(period) }.onSuccess { data = data + (key to it); err = null }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; err = it.message ?: "Rekap belum bisa dimuat." }
    }
    if (versus) { ComparePage(null, { versus = false }, if (period == "month") month else startMonth()); return }
    PageFrameFixed("Rekap tontonan", onBack, trailing = {
        Box(Modifier.size(40.dp).clip(CircleShape).clickable { data = data - key; err = null; tick++ }, contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("refresh", 2.2f), "Muat ulang", tint = Nn.Tx, modifier = Modifier.size(20.dp))
        }
    }) {
        val periods = listOf("week" to "Mingguan", "month" to "Bulanan", "year" to "Tahunan")
        val subs = listOf("Minggu ini", "Bulan ini", "Tahun ini")
        LvTabs(periods.map { it.second }, periods.indexOfFirst { it.first == period }, subs) { period = periods[it].first }
        if (period == "month") MonthBar(month, RecapDuels.FIRST, Modifier.padding(top = 12.dp), thisMonth) { month = it }
        val r = data[key]
        if (r == null) {
            Text(err ?: "Memuat rekap…", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 16.dp, start = 4.dp))
            return@PageFrameFixed
        }
        Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // kartu direkam ke layer supaya persis yang tampil di layar bisa disimpan/dibagikan
            Box(Modifier.drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }) { RecapCard(r) }

            fun run(action: suspend (android.graphics.Bitmap) -> Unit) {
                if (busy) return
                busy = true
                scope.launch {
                    runCatching { action(storyBitmap(captureCard(layer))) }.onFailure { com.ninonime.app.ui.common.NnToast.show(it.message ?: "Gagal membuat gambar rekap.") }
                    busy = false
                }
            }
            val label = recapTitle(period, past)
            RecapButton("Bagikan", "send", true, busy, Modifier.fillMaxWidth()) { run { bmp -> shareImage(ctx, bmp, "$label-ku di NinoNime") } }
            RecapButton("Simpan ke galeri", "image", false, busy, Modifier.fillMaxWidth()) {
                run { bmp ->
                    val ok = saveToGallery(ctx, bmp, "NinoNime-${label.replace(' ', '-')}")
                    com.ninonime.app.ui.common.NnToast.show(if (ok) "Tersimpan di galeri (Pictures/NinoNime)." else "Menyimpan butuh Android 10. Pakai Bagikan saja.")
                }
            }
            RecapButton("Bandingkan dengan teman", "user", false, busy, Modifier.fillMaxWidth()) { versus = true }
            Text("Gambarnya 9:16, pas untuk story.", fontSize = 12.sp, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
internal fun RecapButton(text: String, icon: String, filled: Boolean, busy: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(CircleShape).then(if (filled) Modifier.background(Nn.Red) else Modifier.background(Nn.S1).border(1.dp, Nn.Line, CircleShape))
            .clickable(enabled = !busy, onClick = onClick).padding(vertical = 15.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) CircularProgressIndicator(color = Nn.Tx, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        else {
            Icon(NnIcons.get(icon, 2.2f), null, tint = if (filled) Color.White else Nn.Tx, modifier = Modifier.size(18.dp))
            Text(text, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = if (filled) Color.White else Nn.Tx, modifier = Modifier.padding(start = 8.dp))
        }
    }
}
