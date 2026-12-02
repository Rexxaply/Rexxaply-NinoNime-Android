package com.ninonime.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Announcement
import com.ninonime.app.data.Dev
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.launch

private val DAYS = listOf(1 to "1 hari", 3 to "3 hari", 7 to "7 hari", 0 to "Sampai dilepas")

/** Tab Pengumuman: buat (sematkan di Chat publik / notifikasi ke semua), lepas sematan, tarik. */
@Composable
internal fun DevAnnounce() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var pin by rememberSaveable { mutableStateOf(true) }
    var push by rememberSaveable { mutableStateOf(false) }
    var days by rememberSaveable { mutableStateOf(3) }
    var busy by remember { mutableStateOf(false) }
    var list by remember { mutableStateOf<List<Announcement>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var askSend by remember { mutableStateOf(false) }
    var askDel by remember { mutableStateOf<Announcement?>(null) }
    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()
    suspend fun load() { try { list = Dev.announcements(); err = null } catch (e: Exception) { err = e.message ?: "Gagal memuat." } }
    LaunchedEffect(Unit) { load() }

    DevHead("Pengumuman baru")
    DevCard {
        NnField("Judul", title, { title = it.take(80) }, placeholder = "Contoh: Maintenance server malam ini")
        NnField("Isi (opsional)", body, { body = it.take(500) }, placeholder = "Detail singkat untuk pembaca")
        ToggleRow("Sematkan di chat publik", "Menempel di atas Chat publik", pin) { pin = it }
        if (pin) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DAYS.forEach { (v, l) ->
                Text(l, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (days == v) Nn.Gold else Nn.Mu,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (days == v) Nn.Gold.copy(alpha = .16f) else Nn.S2).clickable { days = v }.padding(horizontal = 10.dp, vertical = 7.dp))
            }
        }
        ToggleRow("Kirim notifikasi ke semua", "Masuk ke lonceng semua pengguna NinoNime, sekali saja. Matikan untuk info kecil.", push) { push = it }
        NnButton("Kirim pengumuman", { if (title.isBlank()) toast("Isi judul pengumuman dulu") else askSend = true }, busy = busy, icon = "bell")
    }
    DevHead("Pengumuman terakhir")
    err?.let { DevCard { Text(it, style = MaterialTheme.typography.bodySmall, color = Nn.RedT); Text("Jalankan supabase/nn-dev.sql di SQL Editor Supabase bila fungsi belum ada.", style = MaterialTheme.typography.bodySmall) } }
    val l = list
    if (l != null && l.isEmpty()) DevCard { Text("Belum ada pengumuman.", style = MaterialTheme.typography.bodySmall) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        l.orEmpty().forEach { a ->
            DevCard {
                Row { Text(a.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)); Text(fmtWhen(a.createdAt), fontSize = 11.sp, color = Nn.Mu) }
                if (a.body.isNotBlank()) Text(a.body, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DevChip(if (a.live) "Tersemat" + (a.pinnedUntil?.let { " · sampai ${fmtWhen(it)}" } ?: "") else "Tidak disematkan", if (a.live) Nn.Ok else Nn.Mu)
                    DevChip(if (a.push) "Notifikasi ke ${a.sent}" else "Tanpa notifikasi", Nn.Mu)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DevBtn(if (a.live) "Lepas dari chat" else "Sematkan lagi") { scope.launch { try { Dev.pin(a.id, !a.live); load() } catch (e: Exception) { toast(e.message ?: "Gagal.") } } }
                    DevBtn("Tarik pengumuman", Nn.RedT) { askDel = a }
                }
            }
        }
    }
    if (askSend) AlertDialog(
        onDismissRequest = { askSend = false }, containerColor = Nn.S2,
        title = { Text("Kirim pengumuman?", style = MaterialTheme.typography.titleMedium) },
        text = { Text("“${title.trim()}”" + if (push) "\n\nNotifikasi akan masuk ke semua pengguna NinoNime dan tidak bisa dibatalkan sebagian (hanya bisa ditarik dari lonceng)." else "", style = MaterialTheme.typography.bodyMedium) },
        dismissButton = { TextButton({ askSend = false }) { Text("Batal", color = Nn.Mu) } },
        confirmButton = {
            TextButton({
                askSend = false; busy = true
                scope.launch {
                    try {
                        val n = Dev.post(title.trim(), body.trim(), pin, days, push)
                        toast(if (push) "Terkirim ke $n pengguna" else "Pengumuman terkirim")
                        title = ""; body = ""; load()
                    } catch (e: Exception) { toast(e.message ?: "Gagal mengirim.") }
                    busy = false
                }
            }) { Text("Kirim", color = Nn.Gold) }
        },
    )
    askDel?.let { a ->
        AlertDialog(
            onDismissRequest = { askDel = null }, containerColor = Nn.S2,
            title = { Text("Tarik pengumuman?", style = MaterialTheme.typography.titleMedium) },
            text = { Text("“${a.title}” hilang dari Chat publik dan dari lonceng semua pengguna.", style = MaterialTheme.typography.bodyMedium) },
            dismissButton = { TextButton({ askDel = null }) { Text("Batal", color = Nn.Mu) } },
            confirmButton = { TextButton({ askDel = null; scope.launch { try { Dev.withdraw(a.id); toast("Pengumuman ditarik"); load() } catch (e: Exception) { toast(e.message ?: "Gagal.") } } }) { Text("Tarik", color = Nn.RedT) } },
        )
    }
}

@Composable
private fun ToggleRow(title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleSmall); Text(sub, style = MaterialTheme.typography.bodySmall) }
        Switch(checked = on, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = Nn.Gold, checkedThumbColor = Nn.Bg, uncheckedTrackColor = Nn.S2, uncheckedThumbColor = Nn.Mu, uncheckedBorderColor = Nn.Line))
    }
}
