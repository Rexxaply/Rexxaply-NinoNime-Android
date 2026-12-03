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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.MaterialTheme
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val PACKS = listOf(5_000, 10_000, 20_000, 50_000)
private fun rp(n: Int) = "Rp " + "%,d".format(n).replace(',', '.')

/**
 * Top up koin lewat Trakteer: Rp1.000 = 100 koin. Langkah: (1) buat kode sekali pakai, (2) salin, (3) baru tombol Trakteer aktif.
 * Koin masuk otomatis lewat webhook setelah pesan hadiah memuat kode itu.
 */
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
    var waiting by remember { mutableStateOf(false) }

    // setelah dibawa ke Trakteer: cek saldo tiap 5 detik (maks. 2 menit) supaya koin yang masuk langsung terlihat
    LaunchedEffect(waiting) {
        if (!waiting) return@LaunchedEffect
        val before = Wallet.coins
        repeat(24) {
            delay(5_000)
            runCatching { Wallet.refresh() }
            if (Wallet.coins > before) { NnToast.show("Top up masuk: +${Wallet.coins - before} koin"); code = null; copied = false; waiting = false; return@LaunchedEffect }
        }
        waiting = false
    }

    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(18.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(18.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Top up koin", style = MaterialTheme.typography.titleSmall)
        Text("Rp1.000 = 100 koin. Buat kode sekali pakai, salin, lalu tempel di pesan hadiah Trakteer. Koin masuk otomatis ke akunmu beberapa saat setelah bayar.", style = MaterialTheme.typography.bodySmall)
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
        // langkah 1 & 2: kode
        if (code == null) {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Nn.S2).border(1.dp, Nn.Line, RoundedCornerShape(12.dp))
                    .clickable(enabled = !busy) {
                        busy = true
                        scope.launch { try { code = Wallet.topupCode(); copied = false } catch (e: Exception) { NnToast.show(e.message ?: "Gagal membuat kode.") }; busy = false }
                    }.heightIn(min = 48.dp), contentAlignment = Alignment.Center,
            ) { Text(if (busy) "Membuat kode…" else "1 · Buat kode top up", fontWeight = FontWeight.Bold, color = Nn.Gold) }
        } else {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Nn.S2).border(1.dp, if (copied) Nn.Gold else Nn.Line, RoundedCornerShape(12.dp)).clickable {
                    (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(ClipData.newPlainText("kode top up", code))
                    copied = true
                    NnToast.show("Kode disalin. Tempel di pesan hadiah Trakteer.")
                }.heightIn(min = 48.dp).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(code!!, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Gold, letterSpacing = 1.sp)
                Text(if (copied) "Tersalin ✓" else "2 · Salin", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (copied) Nn.Mu else Nn.Gold)
            }
        }
        // langkah 3: aktif hanya setelah kode disalin
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nn.Red).graphicsLayer { alpha = if (copied && valid) 1f else .35f }
                .clickable(enabled = copied && valid) {
                    waiting = true
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TRAKTEER_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }.heightIn(min = 48.dp), contentAlignment = Alignment.Center,
        ) { Text("3 · Bayar ${rp(amount)} di Trakteer", fontWeight = FontWeight.Bold, color = Color.White) }
        Text(
            if (copied) "Di Trakteer, atur hadiah hingga totalnya ${rp(amount)} dan tempel kode di kolom pesan. Hanya kelipatan Rp1.000 yang dihitung."
            else "Tombol Trakteer aktif setelah kode disalin. Kode berlaku 3 hari dan hanya bisa dipakai sekali.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
