package com.ninonime.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Dev
import com.ninonime.app.data.ModItem
import com.ninonime.app.data.Restricted
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.launch

private class Act(val title: String, val msg: String, val ok: String, val run: suspend () -> Unit)

/** Tab Moderasi: pesan chat/komentar terbaru (sembunyikan, hapus, bisukan, blokir) + daftar pengguna dibatasi. */
@Composable
internal fun DevModerate() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var kind by rememberSaveable { mutableStateOf("chat") }
    var items by remember { mutableStateOf<List<ModItem>?>(null) }
    var restricted by remember { mutableStateOf<List<Restricted>>(emptyList()) }
    var err by remember { mutableStateOf<String?>(null) }
    var act by remember { mutableStateOf<Act?>(null) }
    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()
    suspend fun load() {
        try { items = Dev.recent(kind); restricted = Dev.restricted(); err = null }
        catch (e: Exception) { err = e.message ?: "Gagal memuat." }
    }
    LaunchedEffect(kind) { items = null; load() }
    fun run(ok: String, f: suspend () -> Unit) = scope.launch { try { f(); toast(ok); load() } catch (e: Exception) { toast(e.message ?: "Gagal.") } }

    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("chat" to "Chat publik", "comment" to "Komentar").forEach { (k, l) ->
            Text(l, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (kind == k) Nn.Gold else Nn.Mu,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (kind == k) Nn.Gold.copy(alpha = .16f) else Nn.S1).clickable { kind = k }.padding(horizontal = 14.dp, vertical = 9.dp))
        }
    }
    err?.let { DevCard { Text(it, style = MaterialTheme.typography.bodySmall, color = Nn.RedT); Text("Jalankan supabase/nn-dev.sql di SQL Editor Supabase bila fungsi belum ada.", style = MaterialTheme.typography.bodySmall) } }

    DevHead("Pengguna dibatasi · ${restricted.size}")
    if (restricted.isEmpty()) DevCard { Text("Belum ada yang dibisukan atau diblokir.", style = MaterialTheme.typography.bodySmall) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        restricted.forEach { u ->
            DevCard {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(u.name, fontWeight = FontWeight.SemiBold)
                        Text(if (u.banned) "Diblokir" else "Dibisukan sampai ${fmtWhen(u.mutedUntil)}", style = MaterialTheme.typography.bodySmall, color = if (u.banned) Nn.RedT else Nn.Gold)
                    }
                    DevBtn("Cabut") { run("Pembatasan dicabut") { Dev.restrict(u.userId, mute = 0, ban = false) } }
                }
            }
        }
    }

    DevHead(if (kind == "chat") "Pesan chat terbaru" else "Komentar terbaru")
    val l = items
    if (l != null && l.isEmpty()) DevCard { Text("Belum ada.", style = MaterialTheme.typography.bodySmall) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        l.orEmpty().forEach { m ->
            DevCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(m.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f, false))
                    if (m.hidden) DevChip("Disembunyikan", Nn.Mu)
                    if (m.restricted) DevChip("Dibatasi", Nn.RedT)
                    Text(fmtWhen(m.createdAt), fontSize = 11.sp, color = Nn.Mu, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
                if (m.anime != null) Text("Anime #${m.anime}" + (m.episode?.takeIf { it > 0 }?.let { " · Eps $it" } ?: ""), style = MaterialTheme.typography.bodySmall)
                Text(m.body, style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DevBtn(if (m.hidden) "Tampilkan" else "Sembunyikan") { run(if (m.hidden) "Ditampilkan lagi" else "Disembunyikan") { Dev.hide(kind, m.id, !m.hidden) } }
                    DevBtn("Hapus", Nn.RedT) { act = Act("Hapus pesan?", "Pesan dari ${m.name} dihapus permanen.", "Hapus") { Dev.delete(kind, m.id); toast("Dihapus"); load() } }
                }
                if (!m.restricted) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DevBtn("Bisukan 1 jam") { act = Act("Bisukan ${m.name}?", "Tidak bisa mengirim chat atau komentar selama 1 jam.", "Bisukan") { Dev.restrict(m.userId, mute = 60); toast("Dibisukan"); load() } }
                    DevBtn("Blokir", Nn.RedT) { act = Act("Blokir ${m.name}?", "Tidak bisa mengirim chat atau komentar sampai dicabut dari daftar ini.", "Blokir") { Dev.restrict(m.userId, ban = true); toast("Diblokir"); load() } }
                }
            }
        }
    }
    act?.let { a ->
        AlertDialog(
            onDismissRequest = { act = null }, containerColor = Nn.S2,
            title = { Text(a.title, style = MaterialTheme.typography.titleMedium) },
            text = { Text(a.msg, style = MaterialTheme.typography.bodyMedium) },
            dismissButton = { TextButton({ act = null }) { Text("Batal", color = Nn.Mu) } },
            confirmButton = { TextButton({ act = null; scope.launch { try { a.run() } catch (e: Exception) { toast(e.message ?: "Gagal.") } } }) { Text(a.ok, color = Nn.RedT) } },
        )
    }
}
