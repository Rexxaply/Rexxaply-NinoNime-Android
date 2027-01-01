package com.ninonime.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Testers
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Panel developer › Tester: beri atau cabut lencana tester. Hanya akun developer yang diterima server. */
@Composable
internal fun DevTester() {
    val scope = rememberCoroutineScope()
    var q by rememberSaveable { mutableStateOf("") }
    var rows by remember { mutableStateOf<List<Testers.Row>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(q) {
        if (rows != null) delay(250)
        try { rows = Testers.list(q); err = null } catch (e: CancellationException) { throw e } catch (e: Exception) { err = e.message ?: "Daftarnya belum bisa dimuat." }
    }
    fun flip(r: Testers.Row, on: Boolean) {
        if (r.username in busy) return
        fun put(v: Boolean) { rows = rows?.map { if (it.username == r.username) it.copy(on = v) else it } }
        busy = busy + r.username; put(on)
        scope.launch {
            try { Testers.set(r.username, on); NnToast.show(if (on) "${r.name} sekarang punya lencana tester" else "Lencana ${r.name} dicabut") }
            catch (e: CancellationException) { throw e } catch (e: Exception) { put(!on); NnToast.show(e.message ?: "Belum tersimpan. Coba lagi.") }
            finally { busy = busy - r.username }
        }
    }
    DevHead("Lencana tester")
    DevCard {
        Text("Hanya kamu yang bisa memberi dan mencabutnya. Di HP orang lain berubah paling lama satu jam kemudian.", style = MaterialTheme.typography.bodySmall)
        NnField("", q, { q = it.take(30) }, placeholder = "Cari nama atau username", leading = "search")
        val l = rows
        if (err != null) Text(err.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Nn.RedT)
        else if (l == null) Text("Memuat…", style = MaterialTheme.typography.bodySmall)
        else {
            if (q.isBlank()) Text("${l.count { it.on }} orang punya lencana", style = MaterialTheme.typography.bodySmall, color = Nn.Gold)
            if (l.isEmpty()) Text("Tidak ada pengguna dengan nama itu.", style = MaterialTheme.typography.bodySmall)
            l.forEach { r ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Avatar(r.name, r.avatar, 38)
                    Column(Modifier.weight(1f)) {
                        Text(r.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("@${r.username}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Switch(r.on, { flip(r, it) }, colors = SwitchDefaults.colors(checkedTrackColor = Nn.Gold, checkedThumbColor = Nn.Bg, uncheckedTrackColor = Nn.S2, uncheckedThumbColor = Nn.Mu, uncheckedBorderColor = Nn.Line))
                }
            }
        }
    }
}
