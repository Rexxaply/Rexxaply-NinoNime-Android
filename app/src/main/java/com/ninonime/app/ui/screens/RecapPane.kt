package com.ninonime.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Exp
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

/** Tab Rekap: pilih periode, lihat kartu rekap (RecapCard), lalu simpan ke galeri atau bagikan sebagai gambar. */
@Composable
internal fun RecapPane() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var period by remember { mutableStateOf("week") }
    var data by remember { mutableStateOf<Map<String, Exp.Recap?>>(emptyMap()) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val layer = rememberGraphicsLayer()
    LaunchedEffect(period) {
        if (period !in data) runCatching { Exp.recap(period) }.onSuccess { data = data + (period to it); err = null }.onFailure { err = it.message ?: "Rekap belum bisa dimuat." }
    }
    val periods = listOf("week" to "Mingguan", "month" to "Bulanan", "year" to "Tahunan")
    LvTabs(periods.map { it.second }, periods.indexOfFirst { it.first == period }) { period = periods[it].first }
    val r = data[period]
    if (r == null) {
        Text(err ?: if (period in data) "Rekap belum tersedia (jalankan supabase/nn-exp.sql)." else "Memuat rekap…", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(4.dp))
        return
    }
    // kartu direkam ke layer supaya persis yang tampil di layar bisa disimpan/dibagikan
    Box(Modifier.drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }) { RecapCard(r) }

    fun run(action: suspend (android.graphics.Bitmap) -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            runCatching { action(captureCard(layer)) }.onFailure { Toast.makeText(ctx, it.message ?: "Gagal membuat gambar rekap.", Toast.LENGTH_SHORT).show() }
            busy = false
        }
    }
    val label = recapTitle(period)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RecapButton("Simpan", "image", false, busy, Modifier.weight(1f)) {
            run { bmp ->
                val ok = saveToGallery(ctx, bmp, "NinoNime-${label.replace(' ', '-')}")
                Toast.makeText(ctx, if (ok) "Tersimpan di galeri (Pictures/NinoNime)." else "Simpan butuh Android 10 ke atas. Pakai Bagikan.", Toast.LENGTH_SHORT).show()
            }
        }
        RecapButton("Bagikan", "send", true, busy, Modifier.weight(1f)) { run { bmp -> shareImage(ctx, bmp, "$label-ku di NinoNime") } }
    }
}

@Composable
private fun RecapButton(text: String, icon: String, filled: Boolean, busy: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(CircleShape).then(if (filled) Modifier.background(Nn.Red) else Modifier.background(Nn.S1).border(1.dp, Nn.Line, CircleShape))
            .clickable(enabled = !busy, onClick = onClick).padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) CircularProgressIndicator(color = Nn.Tx, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        else {
            Icon(NnIcons.get(icon, 2.2f), null, tint = if (filled) Color.White else Nn.Tx, modifier = Modifier.size(18.dp))
            Text(text, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = if (filled) Color.White else Nn.Tx, modifier = Modifier.padding(start = 8.dp))
        }
    }
}
