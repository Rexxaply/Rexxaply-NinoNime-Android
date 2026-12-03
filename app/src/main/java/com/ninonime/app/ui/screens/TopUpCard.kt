package com.ninonime.app.ui.screens

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Supa
import com.ninonime.app.data.Wallet
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.launch

private val PACKS = listOf(5_000, 10_000, 20_000, 50_000)
/** Kurs: Rp5.000 = 1.000 koin (Rp1.000 = 200 koin). Samakan dengan SQL nn_topup_credit. */
private fun coinsOf(rp: Int) = rp / 5
/** Tautan halaman Saweria. */
private const val SAWERIA_URL = "https://saweria.co/rexxa0"
private class Provider(val key: String, val name: String, val url: String)
private val PROVIDERS = listOf(Provider("saweria", "Saweria", SAWERIA_URL), Provider("trakteer", "Trakteer", TRAKTEER_URL))
private fun rp(n: Int) = "Rp " + "%,d".format(n).replace(',', '.')

/**
 * Top up koin lewat Saweria atau Trakteer: Rp5.000 = 1.000 koin. ID top up tetap per akun; satu tombol menyalinnya lalu membuka halaman bayar.
 * Koin masuk otomatis lewat webhook setelah kolom pesan memuat ID itu.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TopUpCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var provKey by remember { mutableStateOf(Supa.prefs().getString("topup_provider", "saweria") ?: "saweria") }
    val prov = PROVIDERS.firstOrNull { it.key == provKey } ?: PROVIDERS[0]
    var code by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun copy(c: String) {
        (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(ClipData.newPlainText("kode top up", c))
        copied = true
        NnToast.show("ID disalin. Tempel di kolom Pesan ${prov.name}.")
    }

    var open by remember { mutableStateOf(false) }
    // ID top up tetap per akun: diambil sekali saat lembar dibuka
    LaunchedEffect(open) {
        if (open && code == null) runCatching { Wallet.topupCode() }.onSuccess { code = it }.onFailure { NnToast.show(it.message ?: "Gagal memuat ID top up.") }
    }

    // kartu ringkas: tombol Top up membuka lembar berisi pilihan jumlah & cara bayar
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(18.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(18.dp)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Top up koin", style = MaterialTheme.typography.titleSmall)
            Text("Rp5.000 = 1.000 koin, masuk otomatis.", style = MaterialTheme.typography.bodySmall, color = Nn.Mu)
        }
        Text(
            "Top up", fontWeight = FontWeight.Bold, color = Color.White,
            modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Nn.Red).clickable { open = true }.padding(horizontal = 22.dp, vertical = 12.dp),
        )
    }
    if (open) ModalBottomSheet(
        onDismissRequest = { open = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Nn.S1, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Top up koin", style = MaterialTheme.typography.titleSmall)
        Text("Rp5.000 = 1.000 koin. Koin masuk otomatis ke akunmu beberapa saat setelah bayar.", style = MaterialTheme.typography.bodySmall)
        // pilih tempat bayar
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PROVIDERS.forEach { pv ->
                val on = pv.key == provKey
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) Nn.Red.copy(alpha = .18f) else Nn.S2)
                        .border(1.dp, if (on) Nn.Red else Nn.Line, RoundedCornerShape(12.dp))
                        .clickable { provKey = pv.key; Supa.prefs().edit().putString("topup_provider", pv.key).apply() }.heightIn(min = 44.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(pv.name, fontWeight = FontWeight.Bold, color = if (on) Nn.Tx else Nn.Mu) }
            }
        }
        // contoh jumlah: hanya pajangan (tidak bisa ditekan); jumlah diketik langsung di halaman bayar
        Text("Contoh jumlah (koin dan rupiah)", fontSize = 12.sp, color = Nn.Mu)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PACKS.forEach { p ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Nn.S2).border(1.dp, Nn.Line, RoundedCornerShape(14.dp)).heightIn(min = 56.dp).padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Text("${coinsOf(p)}", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Gold)
                    Text(rp(p).replace("Rp ", ""), fontSize = 11.sp, color = Nn.Mu)
                }
            }
        }
        // cara bayar: satu kartu berisi kolom yang harus diisi di halaman Trakteer
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nn.S2.copy(alpha = .5f)).border(1.dp, Nn.Line, RoundedCornerShape(14.dp)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Cara bayar lewat ${prov.name}", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("Di halaman ${prov.name} ada beberapa kolom. Isi seperti ini:", style = MaterialTheme.typography.bodySmall, color = Nn.Mu)
            if (prov.key == "saweria") {
                PayRow("NOMINAL") { Text("Bebas, minimal Rp1.000. Rp5 = 1 koin (Rp5.000 = 1.000 koin).", fontSize = 13.sp, color = Nn.Tx) }
                PayRow("DARI") { Text("Nama kamu, bebas.", fontSize = 13.sp, color = Nn.Tx) }
                PayRow("EMAIL") { Text("Bebas.", fontSize = 13.sp, color = Nn.Tx) }
            } else {
                PayRow("JUMLAH") { Text("Ketik di kolom Rp, kelipatan Rp1.000. Rp1.000 = 200 koin.", fontSize = 13.sp, color = Nn.Tx) }
            }
            PayRow("PESAN", hot = true) {
                if (code == null) Text("Memuat ID kamu…", fontSize = 13.sp, color = Nn.Mu)
                else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tempel ID kamu:", fontSize = 13.sp, color = Nn.Tx)
                    Text(code!!, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Gold, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                    Text(
                        if (copied) "Tersalin ✓" else "Salin", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.Black,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Nn.Gold).clickable { copy(code!!) }.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            Text("ID di kolom Pesan wajib diisi supaya koin masuk otomatis. Setelah bayar, balik ke sini dan tekan Cek saldo.", style = MaterialTheme.typography.bodySmall, color = Nn.Mu)
        }
        // satu tombol: salin ID, lalu buka halaman bayar
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nn.Red).graphicsLayer { alpha = if (!busy) 1f else .35f }
                .clickable(enabled = !busy) {
                    busy = true
                    scope.launch {
                        try {
                            val c = code ?: Wallet.topupCode().also { code = it }
                            copy(c)
                            TopUpWatch.start()
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(prov.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        } catch (e: Exception) { NnToast.show(e.message ?: "Gagal memuat ID.") }
                        busy = false
                    }
                }.heightIn(min = 48.dp), contentAlignment = Alignment.Center,
        ) { Text(if (busy) "Memuat ID…" else "Salin ID & buka ${prov.name} ↗", fontWeight = FontWeight.Bold, color = Color.White) }
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nn.S2).border(1.dp, Nn.Line, RoundedCornerShape(14.dp))
                .clickable {
                    scope.launch {
                        if (!TopUpWatch.check()) NnToast.show("Belum masuk. Coba lagi sebentar lagi.")
                    }
                }.heightIn(min = 48.dp), contentAlignment = Alignment.Center,
        ) { Text("Sudah bayar? Cek saldo", fontWeight = FontWeight.Bold, color = Nn.Gold) }
        Text("ID ini tetap milik akunmu dan bisa dipakai di setiap top up. Trakteer menghitung kelipatan Rp1.000, Saweria per Rp5.", style = MaterialTheme.typography.bodySmall, color = Nn.Mu)
    }
    }
}

@Composable
private fun PayRow(label: String, hot: Boolean = false, content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (hot) Nn.Gold.copy(alpha = .14f) else Nn.S2)
            .border(1.dp, if (hot) Nn.Gold else Nn.Line, RoundedCornerShape(10.dp)).heightIn(min = 44.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Mu, letterSpacing = .5.sp, modifier = Modifier.width(56.dp))
        Box(Modifier.weight(1f)) { content() }
    }
}
