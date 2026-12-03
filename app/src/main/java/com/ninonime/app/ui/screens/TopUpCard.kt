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
import com.ninonime.app.data.Wallet
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.launch

private val PACKS = listOf(5_000, 10_000, 20_000, 50_000)
private fun rp(n: Int) = "Rp " + "%,d".format(n).replace(',', '.')

/**
 * Top up koin lewat Trakteer: Rp1.000 = 100 koin. Satu tombol membuat kode sekali pakai, menyalinnya, lalu membuka Trakteer.
 * Koin masuk otomatis lewat webhook setelah pesan hadiah memuat kode itu.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TopUpCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pick by remember { mutableStateOf(1) }
    var custom by remember { mutableStateOf("") }          // jumlah rupiah ketikan sendiri; kosong = pakai paket
    // jumlah efektif: ketikan (dibulatkan ke bawah ke kelipatan Rp1.000, maks Rp1.000.000) atau paket terpilih
    val typed = custom.toLongOrNull()?.coerceAtMost(1_000_000L)?.let { (it / 1000 * 1000).toInt() }
    val amount = if (custom.isEmpty()) PACKS[pick] else (typed ?: 0)
    val valid = amount >= 1000
    var code by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun copy(c: String) {
        (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(ClipData.newPlainText("kode top up", c))
        copied = true
        NnToast.show("Kode disalin. Tempel di kolom Pesan Trakteer.")
    }

    // top up terdeteksi (TopUpWatch, tingkat aplikasi) -> kode lama sudah terpakai
    LaunchedEffect(TopUpWatch.doneCount) { if (TopUpWatch.doneCount > 0) { code = null; copied = false } }

    var open by remember { mutableStateOf(false) }
    // kartu ringkas: tombol Top up membuka lembar berisi pilihan jumlah & cara bayar
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(18.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(18.dp)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Top up koin", style = MaterialTheme.typography.titleSmall)
            Text("Rp1.000 = 100 koin, masuk otomatis.", style = MaterialTheme.typography.bodySmall, color = Nn.Mu)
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
        Text("Rp1.000 = 100 koin. Koin masuk otomatis ke akunmu beberapa saat setelah bayar.", style = MaterialTheme.typography.bodySmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PACKS.forEachIndexed { i, p ->
                val on = custom.isEmpty() && pick == i
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) Nn.Red.copy(alpha = .18f) else Nn.S2)
                        .border(1.dp, if (on) Nn.Red else Nn.Line, RoundedCornerShape(14.dp)).clickable { pick = i; custom = "" }.heightIn(min = 56.dp).padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Text("${p / 10}", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Gold)
                    Text(rp(p).replace("Rp ", ""), fontSize = 11.sp, color = Nn.Mu)
                }
            }
        }
        // jumlah lain: ketik sendiri
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Nn.S2).border(1.dp, if (custom.isNotEmpty()) Nn.Red else Nn.Line, RoundedCornerShape(12.dp))
                .heightIn(min = 48.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Rp", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Nn.Mu)
            BasicTextField(
                value = custom, onValueChange = { v -> custom = v.filter { it.isDigit() }.take(7).trimStart('0') },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = TextStyle(color = Nn.Tx, fontSize = 15.sp, fontWeight = FontWeight.Bold), cursorBrush = SolidColor(Nn.Gold),
                modifier = Modifier.weight(1f),
                decorationBox = { inner -> if (custom.isEmpty()) Text("Jumlah lain (kelipatan 1.000)", fontSize = 14.sp, color = Nn.Mu); inner() },
            )
            if (custom.isNotEmpty()) Text(if (valid) "= ${amount / 10} koin" else "min. Rp1.000", fontSize = 12.sp, color = if (valid) Nn.Gold else Nn.Red)
        }
        // cara bayar: satu kartu berisi kolom yang harus diisi di halaman Trakteer
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nn.S2.copy(alpha = .5f)).border(1.dp, Nn.Line, RoundedCornerShape(14.dp)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Cara bayar lewat Trakteer", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("Di halaman Trakteer ada beberapa kolom. Isi seperti ini:", style = MaterialTheme.typography.bodySmall, color = Nn.Mu)
            PayRow("JUMLAH") {
                Text(if (valid) "Ketik ${rp(amount)} di kolom Rp · ${amount / 10} koin" else "Pilih atau ketik jumlah dulu", fontSize = 13.sp, color = if (valid) Nn.Tx else Nn.Mu)
            }
            PayRow("PESAN", hot = true) {
                if (code == null) Text("Kode dibuat saat tombol di bawah ditekan, lalu ditempel di sini.", fontSize = 13.sp, color = Nn.Tx)
                else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tempel kode:", fontSize = 13.sp, color = Nn.Tx)
                    Text(code!!, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Gold, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                    Text(
                        if (copied) "Tersalin ✓" else "Salin", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.Black,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Nn.Gold).clickable { copy(code!!) }.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            Text("Kode di kolom Pesan wajib diisi supaya koin masuk otomatis. Setelah bayar, balik ke sini dan tekan Cek saldo.", style = MaterialTheme.typography.bodySmall, color = Nn.Mu)
        }
        // satu tombol: buat kode (kalau belum ada), salin, lalu buka Trakteer
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nn.Red).graphicsLayer { alpha = if (valid && !busy) 1f else .35f }
                .clickable(enabled = valid && !busy) {
                    busy = true
                    scope.launch {
                        try {
                            val c = code ?: Wallet.topupCode().also { code = it }
                            copy(c)
                            TopUpWatch.start()
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TRAKTEER_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        } catch (e: Exception) { NnToast.show(e.message ?: "Gagal membuat kode.") }
                        busy = false
                    }
                }.heightIn(min = 48.dp), contentAlignment = Alignment.Center,
        ) { Text(if (busy) "Membuat kode…" else "Salin kode & buka Trakteer ↗", fontWeight = FontWeight.Bold, color = Color.White) }
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nn.S2).border(1.dp, Nn.Line, RoundedCornerShape(14.dp))
                .clickable {
                    scope.launch {
                        if (!TopUpWatch.check()) NnToast.show("Belum masuk. Coba lagi sebentar lagi.")
                    }
                }.heightIn(min = 48.dp), contentAlignment = Alignment.Center,
        ) { Text("Sudah bayar? Cek saldo", fontWeight = FontWeight.Bold, color = Nn.Gold) }
        Text("Kode berlaku 3 hari dan hanya bisa dipakai sekali. Hanya kelipatan Rp1.000 yang dihitung.", style = MaterialTheme.typography.bodySmall, color = Nn.Mu)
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
