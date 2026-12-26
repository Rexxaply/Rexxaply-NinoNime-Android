package com.ninonime.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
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
 * Store: semua item berbayar di satu tempat. Satu bingkai toko membuka satu paket: bingkai avatar + tema bubble chat dan label rank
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
    fun toast(s: String) = com.ninonime.app.ui.common.NnToast.show(s)
    fun act(id: String, f: suspend () -> String) { if (busyId != null) return; busyId = id; scope.launch { try { toast(f()) } catch (e: Exception) { toast(e.message ?: "Gagal.") }; busyId = null } }
    LaunchedEffect(Unit) { runCatching { Wallet.refresh() } }

    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text("${Wallet.coins} koin", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Gold)
            Text("Beli bundle, dekorasi profil, dan bingkai dengan koin.", style = MaterialTheme.typography.bodySmall)
        }
        DevBtn(if (Wallet.dailyReady) "Ambil bonus" else "Sudah diambil", if (Wallet.dailyReady) Nn.Gold else Nn.Mu) { if (Wallet.dailyReady) act("daily") { Wallet.daily() } }
    }
    TopUpCard()
    CosmeticStore(classic = {
        Text("Bingkai avatar + bubble chat + label rank bertema sama.", color = Nn.Mu, fontSize = 12.5.sp, modifier = Modifier.padding(start = 4.dp))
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
        // tablet (lebar ≥ 600dp): 2 kolom kartu
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cols = if (maxWidth >= 600.dp) 2 else 1
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (row in items.chunked(cols)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (f in row) Box(Modifier.weight(1f)) {
                        FxWhenVisible { StoreCard(f, lv.color, lv.lv, lv.rank, busyId == f.id) { act(f.id) { if (f.id in Wallet.owned) Wallet.use(f.id) else Wallet.buy(f.id) } } }
                    }
                    repeat(cols - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(16.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(16.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Cara dapat koin", style = MaterialTheme.typography.titleSmall)
            for ((a, b) in listOf(
                "Bonus harian" to "+30 · hari ke-7 beruntun +50",
                "Selesai menonton" to "+5 sampai +25 sesuai durasi · maks 100/hari",
                "Chat publik" to "+1 · maks 10/hari",
                "Komentar" to "+3 · maks 30/hari",
            )) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(a, style = MaterialTheme.typography.bodySmall, color = Nn.Tx)
                Text(b, style = MaterialTheme.typography.bodySmall, color = Nn.Gold)
            }
            Text("Login dan nonton rutin 2 minggu ≈ 800 koin.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp))
        }
        Text(
            if (Wallet.premiumUntil.isNotEmpty()) "Bingkai Trakteer aktif sampai ${Wallet.premiumUntil}, lalu terkunci dan kembali ke bingkai rank."
            else "Item bertanda Trakteer tidak bisa dibeli dengan koin. Top up minimal Rp20.000 sekali untuk membuka semuanya selama 30 hari.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 4.dp, top = 12.dp))
    })
}

/** Satu paket di Store: pratinjau bingkai avatar, bubble chat, dan label rank dengan tema yang sama. */
@Composable
private fun StoreCard(f: com.ninonime.app.data.ShopFrame, rankColor: androidx.compose.ui.graphics.Color, lv: Int, rank: String, busy: Boolean, onClick: () -> Unit) {
    val owned = f.id in Wallet.owned
    val using = Wallet.frame == f.id
    val locked = f.premium && !owned
    val price = f.price.takeIf { !f.premium && !owned }
    val sub = if (f.premium) (if (owned) (if (Wallet.premiumUntil.isNotEmpty()) "Aktif sampai ${Wallet.premiumUntil}" else "Pendukung Trakteer") else "Top up Rp20.000+ · 30 hari") else if (owned) "Dimiliki" else "${f.price} koin"
    val idx = Sov.themeOf(f.id).takeIf { it >= 0 } ?: Frames.tierOf(lv)
    val p = Account.profile
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.padding(frameMargin(f.id, Frames.tierOf(lv), 56.dp)).size(64.dp).frameRing(f.id, rankColor, Frames.tierOf(lv)).padding(4.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxWidth().height(56.dp).clip(CircleShape).background(Nn.S2), contentAlignment = Alignment.Center) {
                    val ini = (p?.name?.takeIf { it.isNotBlank() } ?: Account.displayName).take(1).uppercase().ifEmpty { "?" }
                    Text(ini, color = Nn.Gold, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                    p?.avatar?.let { com.ninonime.app.ui.common.AvatarImage(it, Modifier.fillMaxWidth().height(56.dp)) }
                }
            }
            Column(Modifier.weight(1f)) {
                Text(f.name, style = MaterialTheme.typography.titleSmall)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = if (locked) Nn.Gold else Nn.Mu)
            }
            when {
                using -> Text("Dipakai", color = Nn.Ok, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                locked -> {}
                busy -> androidx.compose.material3.CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                owned -> DevBtn("Pakai", Nn.Gold, onClick)
                price != null -> DevBtn("Beli · $price", if (Wallet.coins >= price) Nn.Gold else Nn.Mu, onClick)
            }
        }
        // pratinjau tema yang sama untuk bubble chat dan label rank
        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
            Column(Modifier.chatFrame(idx).padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text("Halo semuanya!", fontSize = 13.sp, color = Nn.Tx)
                Text("12.00", fontSize = 9.sp, color = Nn.Mu, modifier = Modifier.align(Alignment.End))
            }
        }
    }
}
