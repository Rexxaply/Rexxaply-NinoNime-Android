package com.ninonime.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.ninonime.app.data.Health
import com.ninonime.app.data.HealthInfo
import com.ninonime.app.data.OrphanInfo
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.launch

/**
 * Tab Kesehatan: sumber/pemutar yang sering gagal (7 hari), beban harian sebagai pengganti pantauan egress
 * (angka egress asli hanya ada di dasbor Supabase), dan pemeriksa berkas yatim R2 (lihat dulu, hapus hanya setelah dikonfirmasi).
 * SQL: supabase/nn-health.sql.
 */
@Composable
internal fun DevHealth() {
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<HealthInfo?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var orph by remember { mutableStateOf<List<OrphanInfo>?>(null) }
    var busy by remember { mutableStateOf(false) }
    suspend fun load() { try { info = Health.load(); err = null } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { err = e.message ?: "Gagal memuat." } }
    LaunchedEffect(Unit) { load() }

    err?.let { DevCard { Text(it, style = MaterialTheme.typography.bodySmall, color = Nn.RedT); Text("Kalau soal fungsi tidak ditemukan, jalankan supabase/nn-health.sql di SQL Editor Supabase.", style = MaterialTheme.typography.bodySmall) } }
    val h = info
    if (h != null) {
        DevHead("Sumber & pemutar bermasalah (7 hari)")
        DevCard {
            if (h.errors.isEmpty()) Text("Belum ada galat tercatat. Bagus.", style = MaterialTheme.typography.bodySmall, color = Nn.Mu)
            h.errors.forEach { e ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DevChip(e.kind, if (e.kind == "crash") Nn.RedT else Nn.Gold)
                        Text(e.ctx.ifBlank { "-" }, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text("${e.n}× · ${e.users} akun", fontSize = 12.sp, color = Nn.Mu)
                    }
                    Text("24 jam: ${e.n24} · terakhir ${fmtWhen(e.last)}", fontSize = 11.5.sp, color = Nn.Mu)
                    Text(e.msg, fontSize = 11.5.sp, color = Nn.Soft, maxLines = 3)
                }
            }
            if (h.errors.isNotEmpty()) DevBtn("Bersihkan log galat", Nn.RedT) { scope.launch { runCatching { Health.clearErrors() }; load() } }
        }
        DevHead("Beban harian (7 hari)")
        DevCard {
            Row(Modifier.fillMaxWidth()) {
                Text("Hari", fontSize = 11.sp, color = Nn.Mu, modifier = Modifier.weight(1.3f))
                for (t in listOf("Aktif", "Chat", "Komen", "Galat")) Text(t, fontSize = 11.sp, color = Nn.Mu, modifier = Modifier.weight(1f))
            }
            h.days.forEach { d ->
                Row(Modifier.fillMaxWidth()) {
                    Text(d.day.takeLast(5), fontSize = 12.5.sp, modifier = Modifier.weight(1.3f))
                    for (v in listOf(d.users, d.chat, d.comments, d.errors)) Text("$v", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                }
            }
            Text("Ini indikator beban, bukan egress. Angka egress asli ada di dasbor Supabase → Usage.", fontSize = 11.5.sp, color = Nn.Mu)
        }
    }
    DevReports()
    DevHead("Berkas yatim di R2")
    DevCard {
        Text("Berkas yang tidak dipakai profil/stiker mana pun dan sudah lebih dari 3 hari. Periksa dulu, hapus hanya bila angkanya masuk akal.", fontSize = 12.sp, color = Nn.Mu)
        orph?.forEach { o -> Text("${o.worker}: ${o.orphans} yatim dari ${o.scanned} berkas (${fmtBytes(o.bytes)})" + if (o.deleted > 0) " · ${o.deleted} dihapus" else "", fontSize = 12.5.sp) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DevBtn(if (busy) "Memeriksa…" else "Periksa") {
                if (!busy) scope.launch { busy = true; try { orph = Health.orphans(false) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { NnToast.show(e.message ?: "Gagal memeriksa.") }; busy = false }
            }
            val n = orph?.sumOf { it.orphans } ?: 0L
            if (n > 0) DevBtn("Hapus yatim (maks 500 per Worker)", Nn.RedT) {
                if (!busy) scope.launch { busy = true; try { orph = Health.orphans(true); NnToast.show("Dihapus. Periksa lagi untuk sisanya.") } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { NnToast.show(e.message ?: "Gagal menghapus.") }; busy = false }
            }
        }
    }
}
