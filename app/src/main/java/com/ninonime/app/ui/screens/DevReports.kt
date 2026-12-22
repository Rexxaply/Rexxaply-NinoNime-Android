package com.ninonime.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.BrokenReport
import com.ninonime.app.data.PlayerReport
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.player.ReportLogic
import com.ninonime.app.ui.player.serverDisplayName
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Laporan video rusak dari pengguna (bagian tab Kesehatan). SQL: supabase/nn-player-report.sql. */
@Composable
internal fun DevReports() {
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<BrokenReport>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    suspend fun load() {
        try { list = PlayerReport.list(); err = null } catch (e: CancellationException) { throw e } catch (e: Exception) { err = e.message ?: "Gagal memuat." }
    }
    LaunchedEffect(Unit) { load() }

    DevHead("Laporan video rusak")
    DevCard {
        err?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = Nn.RedT)
            Text("Kalau soal fungsi tidak ditemukan, jalankan supabase/nn-player-report.sql di SQL Editor Supabase.", style = MaterialTheme.typography.bodySmall)
        }
        if (list?.isEmpty() == true) Text("Belum ada laporan.", style = MaterialTheme.typography.bodySmall, color = Nn.Mu)
        list?.forEach { r ->
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(r.title.ifBlank { "-" }, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 2, modifier = Modifier.weight(1f))
                    Text("${r.users} akun", fontSize = 12.sp, color = Nn.Gold)
                }
                Text("${r.category.lowercase()} · ep ${r.episode} · ${serverDisplayName(r.server).ifBlank { "tanpa server" }} (${r.server.ifBlank { "-" }}) · ${r.source}", fontSize = 11.5.sp, color = Nn.Mu)
                Text("${ReportLogic.label(r.reason)} · ${fmtWhen(r.last)} · v${r.ver}", fontSize = 11.5.sp, color = Nn.Soft)
                DevBtn("Tandai selesai") {
                    scope.launch {
                        try { PlayerReport.done(r.id); load() } catch (e: CancellationException) { throw e } catch (e: Exception) { NnToast.show(e.message ?: "Gagal menghapus.") }
                    }
                }
            }
        }
    }
}
