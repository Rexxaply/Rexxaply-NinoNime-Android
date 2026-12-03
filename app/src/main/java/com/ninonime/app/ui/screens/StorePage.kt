package com.ninonime.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Level
import com.ninonime.app.data.Wallet
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.launch

/**
 * Store: semua item berbayar di satu tempat. Satu bingkai toko membuka satu paket: bingkai avatar + tema bubble chat, nameplate, dan label rank
 * dengan nama yang sama (dipilih di Tampilan chat). Dibeli dengan koin, atau khusus pendukung Trakteer.
 */
@Composable
internal fun StorePage() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busyId by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf(0) }
    val p = Account.profile
    val lv = Level.of(p?.exp ?: 0, p?.role.orEmpty())
    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()
    fun act(id: String, f: suspend () -> String) { if (busyId != null) return; busyId = id; scope.launch { try { toast(f()) } catch (e: Exception) { toast(e.message ?: "Gagal.") }; busyId = null } }
    LaunchedEffect(Unit) { runCatching { Wallet.refresh() } }

    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text("${Wallet.coins} koin", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Gold)
            Text("Satu item = bingkai avatar + bubble chat + nameplate + label rank bertema sama.", style = MaterialTheme.typography.bodySmall)
        }
        DevBtn(if (Wallet.dailyReady) "Ambil +20" else "Sudah diambil", if (Wallet.dailyReady) Nn.Gold else Nn.Mu) { if (Wallet.dailyReady) act("daily") { Wallet.daily() } }
    }
    Row(Modifier.padding(top = 12.dp, bottom = 4.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Semua", "Koin", "Trakteer", "Dimiliki").forEachIndexed { i, t ->
            Text(
                t, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (filter == i) androidx.compose.ui.graphics.Color.White else Nn.Soft,
                modifier = Modifier.clip(CircleShape).background(if (filter == i) Nn.Red else Nn.S2).clickable { filter = i }.padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }
    val items = Wallet.shop.filter {
        when (filter) { 1 -> !it.premium; 2 -> it.premium; 3 -> it.id in Wallet.owned; else -> true }
    }
    if (Wallet.shop.isEmpty()) Text("Memuat store…", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(4.dp))
    else if (items.isEmpty()) Text("Tidak ada item di kategori ini.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(4.dp))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { f -> ShopTile(f, lv.color, lv.lv, busyId == f.id) { act(f.id) { if (f.id in Wallet.owned) Wallet.use(f.id) else Wallet.buy(f.id) } } }
    }
    Text("Item bertanda Trakteer tidak dijual dengan koin. Kirim dukungan lewat kartu Traktir NinoNime, lalu developer mengaktifkannya untuk akunmu.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 4.dp, top = 12.dp))
}
