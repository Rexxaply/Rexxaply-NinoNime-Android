package com.ninonime.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Dev
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.launch

/** Panel developer › Akses Toggle 18+: aktifkan / cabut izin toggle 18+ sebuah akun lewat Kode ID Top Up miliknya. */
@Composable
internal fun DevMature() {
    val scope = rememberCoroutineScope()
    var code by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    fun run(on: Boolean) {
        if (code.isBlank()) { result = "Isi Kode ID Top Up dulu"; failed = true; return }
        if (busy) return
        scope.launch {
            busy = true
            try { result = Dev.setMatureAccess(code, on); failed = !result.orEmpty().startsWith("Akses 18+") }
            catch (e: Exception) { result = e.message ?: "Gagal."; failed = true }
            busy = false
        }
    }
    DevHead("Akses Toggle 18+")
    DevCard {
        NnField("Kode ID Top Up", code, { code = it.trim().uppercase().take(20) }, placeholder = "TU-XXXXXXXX")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DevBtn("Aktifkan", Nn.Gold) { run(true) }
            DevBtn("Nonaktifkan / Cabut", Nn.RedT) { run(false) }
        }
        if (busy) Text("Memproses…", style = MaterialTheme.typography.bodySmall)
        result?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (failed) Nn.RedT else Nn.Gold) }
        Text("Kode ada di Akun › Top Up pengguna (juga ikut terkirim lewat tombol Hubungi). Pencabutan langsung mematikan toggle di HP pengguna saat aplikasinya memeriksa izin lagi.", style = MaterialTheme.typography.bodySmall)
    }
}
