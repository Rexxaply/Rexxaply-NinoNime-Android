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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Dev
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.launch

/** Tab Pendukung: aktifkan bingkai premium untuk pendukung Trakteer dan tambah koin secara manual. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun DevSupport() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var user by rememberSaveable { mutableStateOf("") }
    var frame by rememberSaveable { mutableStateOf("sov_06") }
    var coins by rememberSaveable { mutableStateOf("") }
    var list by remember { mutableStateOf<List<Dev.Grant>>(emptyList()) }
    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()
    suspend fun load() { runCatching { list = Dev.grants() } }
    LaunchedEffect(Unit) { load(); runCatching { com.ninonime.app.data.Wallet.refresh() } }
    // semua bingkai toko (nama dari katalog server); yang khusus Trakteer ditaruh paling depan
    val frames = com.ninonime.app.data.Wallet.shop.sortedByDescending { it.premium }
    fun nameOf(id: String) = frames.firstOrNull { it.id == id }?.name ?: id
    fun run(f: suspend () -> String) = scope.launch { try { toast(f()); load() } catch (e: Exception) { toast(e.message ?: "Gagal.") } }

    DevHead("Pendukung Trakteer")
    DevCard {
        NnField("Email pendukung", user, { user = it.trim().take(80) }, placeholder = "email akun pendukung", keyboard = KeyboardOptions(keyboardType = KeyboardType.Email))
        Text("Pilih bingkai (★ = khusus Trakteer)", style = MaterialTheme.typography.labelMedium, color = Nn.Mu)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (frames.isEmpty()) Text("Memuat daftar bingkai…", style = MaterialTheme.typography.bodySmall)
            frames.forEach { f ->
                val id = f.id; val name = (if (f.premium) "★ " else "") + f.name
                Text(name, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (frame == id) Nn.Gold else Nn.Mu,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (frame == id) Nn.Gold.copy(alpha = .16f) else Nn.S2).clickable { frame = id }.padding(horizontal = 12.dp, vertical = 8.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DevBtn("Berikan bingkai", Nn.Gold) { if (!user.contains('@')) toast("Isi email yang valid dulu") else run { Dev.grantFrame(user, frame, true) } }
            DevBtn("Cabut", Nn.RedT) { if (!user.contains('@')) toast("Isi email yang valid dulu") else run { Dev.grantFrame(user, frame, false) } }
        }
    }
    DevHead("Tambah koin")
    DevCard {
        NnField("Jumlah koin", coins, { coins = it.filter { c -> c.isDigit() || c == '-' }.take(6) }, placeholder = "contoh 500", keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
        DevBtn("Tambahkan ke ${user.ifBlank { "…" }}", Nn.Gold) {
            val n = coins.toIntOrNull()
            if (!user.contains('@') || n == null || n == 0) toast("Isi email dan jumlah koin") else run { Dev.grantCoins(user, n) }
        }
        Text("Gunakan angka negatif untuk mengurangi. Pemberian dicatat di log koin server.", style = MaterialTheme.typography.bodySmall)
    }
    DevHead("Bingkai Trakteer terbaru")
    if (list.isEmpty()) DevCard { Text("Belum ada.", style = MaterialTheme.typography.bodySmall) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        list.forEach { g -> DevCard { Row { Text(g.who, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)); Text("${nameOf(g.frame)} · ${fmtWhen(g.createdAt)}", fontSize = 12.sp, color = Nn.Mu) } } }
    }
}
