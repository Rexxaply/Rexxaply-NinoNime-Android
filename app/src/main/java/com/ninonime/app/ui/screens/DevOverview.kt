package com.ninonime.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Dev
import com.ninonime.app.data.DevStats
import com.ninonime.app.data.DevStorage
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.launch

private class Clean(val kind: String, val title: String, val sub: String, val days: Int?)
private val CLEANS = listOf(
    Clean("chat", "Chat publik lama", "Pesan chat lebih tua dari 30 hari", 30),
    Clean("comments", "Komentar lama", "Komentar anime & episode lebih tua dari 180 hari", 180),
    Clean("notifs", "Notifikasi lama", "Isi lonceng lebih tua dari 7 hari", 7),
    Clean("hidden", "Pesan yang disembunyikan", "Hapus permanen semua chat & komentar tersembunyi", null),
    Clean("restrict", "Bisu yang sudah habis", "Catatan pembatasan yang tidak berlaku lagi", null),
)

/** Tab Ringkasan: statistik, penyimpanan database (hanya baca), pembersihan data lama. */
@Composable
internal fun DevOverview() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var stats by remember { mutableStateOf<DevStats?>(null) }
    var sto by remember { mutableStateOf<DevStorage?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf<Clean?>(null) }
    suspend fun load() {
        try { stats = Dev.stats(); sto = Dev.storage(); err = null }
        catch (e: Exception) { err = e.message ?: "Gagal memuat." }
    }
    LaunchedEffect(Unit) { load() }

    err?.let { DevCard { Text(it, style = MaterialTheme.typography.bodySmall, color = Nn.RedT); Text("Kalau pesannya soal fungsi tidak ditemukan, jalankan supabase/nn-dev.sql di SQL Editor Supabase.", style = MaterialTheme.typography.bodySmall) } }
    val s = stats
    if (s == null && err == null) Box(Modifier.fillMaxWidth().padding(30.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.height(26.dp)) }
    if (s != null) {
        DevHead("Statistik")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Stat(Modifier.weight(1f), s.users, "Pengguna aktif"); Stat(Modifier.weight(1f), s.saved, "Anime tersimpan") }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Stat(Modifier.weight(1f), s.chatToday, "Pesan chat hari ini"); Stat(Modifier.weight(1f), s.commentsToday, "Komentar hari ini") }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Stat(Modifier.weight(1f), s.chatTotal + s.commentsTotal, "Total chat + komentar"); Stat(Modifier.weight(1f), s.hidden + s.restricted, "Disembunyikan / dibatasi") }
        }
    }
    val d = sto
    if (d != null) {
        DevHead("Penyimpanan database")
        DevCard {
            val cloud = com.ninonime.app.data.Supa.onBackup
            Row { Text(if (cloud) "Database · server cadangan (Cloud)" else "Database · server utama (laptop)", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)); Text(if (cloud) "${fmtBytes(d.dbBytes)} / ${fmtBytes(d.dbQuota)}" else fmtBytes(d.dbBytes), style = MaterialTheme.typography.bodySmall) }
            if (cloud) {
                val pc = if (d.dbQuota > 0) (d.dbBytes.toFloat() / d.dbQuota).coerceIn(0f, 1f) else 0f
                Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Nn.S2)) {
                    Box(Modifier.fillMaxWidth(maxOf(pc, .015f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(if (pc >= .85f) Nn.RedT else if (pc >= .6f) Nn.Gold else Nn.Ok))
                }
                Text("Batas = paket Free Supabase (500 MB). Database dipakai bersama Ninokuu.", style = MaterialTheme.typography.bodySmall)
            } else Text("Server utama jalan di laptop: batasnya mengikuti ruang disk laptop, jadi tidak ada kuota 500 MB. Database dipakai bersama Ninokuu.", style = MaterialTheme.typography.bodySmall)
            Text("Tabel NinoNime (hanya baca)", style = MaterialTheme.typography.labelMedium, color = Nn.Mu, modifier = Modifier.padding(top = 4.dp))
            d.tables.forEach { t ->
                Row { Text(t.name, fontSize = 13.sp, modifier = Modifier.weight(1f)); Text("%,d baris · %s".format(t.rows, fmtBytes(t.bytes)), fontSize = 12.sp, color = Nn.Mu) }
            }
        }
        DevHead("Pembersihan data")
        DevCard {
            CLEANS.forEachIndexed { i, c ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) { Text(c.title, style = MaterialTheme.typography.titleSmall); Text(c.sub, style = MaterialTheme.typography.bodySmall) }
                    DevBtn("Bersihkan", Nn.RedT) { ask = c }
                }
            }
        }
    }
    ask?.let { c ->
        AlertDialog(
            onDismissRequest = { ask = null }, containerColor = Nn.S2,
            title = { Text("Bersihkan ${c.title.lowercase()}?", style = MaterialTheme.typography.titleMedium) },
            text = { Text("${c.sub}. Data yang dihapus tidak bisa dikembalikan.", style = MaterialTheme.typography.bodyMedium) },
            dismissButton = { TextButton({ ask = null }) { Text("Batal", color = Nn.Mu) } },
            confirmButton = {
                TextButton({
                    ask = null
                    scope.launch {
                        try { val n = Dev.cleanup(c.kind, c.days ?: 0); Toast.makeText(ctx, "$n data dihapus", Toast.LENGTH_SHORT).show(); load() }
                        catch (e: Exception) { Toast.makeText(ctx, e.message ?: "Gagal membersihkan.", Toast.LENGTH_SHORT).show() }
                    }
                }) { Text("Hapus", color = Nn.RedT) }
            },
        )
    }
}

@Composable
private fun Stat(modifier: Modifier, n: Long, label: String) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Nn.S1).padding(14.dp)) {
        Text("%,d".format(n), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Gold)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}
