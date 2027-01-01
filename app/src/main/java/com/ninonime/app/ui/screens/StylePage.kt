package com.ninonime.app.ui.screens

import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.data.Bubbles
import com.ninonime.app.data.BubbleFeat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Level
import com.ninonime.app.data.Style
import com.ninonime.app.data.Wallet
import com.ninonime.app.ui.theme.Nn

/**
 * Kostumisasi tampilan chat: bubble dan label rank dipilih terpisah. Tersedia: tema rank yang sudah terlewat, dan tema bingkai toko
 * yang sudah dimiliki (membeli bingkai membuka temanya). "Otomatis" mengikuti rank saat ini.
 */
@Composable
internal fun StylePage() {
    androidx.compose.runtime.LaunchedEffect(Unit) { Style.sync(); Bubbles.load() }
    val pr = Account.profile
    val lv = Level.of(pr?.exp ?: 0, pr?.role.orEmpty())
    val tier = Frames.tierOf(lv.lv)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Tampil di pesanmu sendiri dan di kartu profilmu. Tema rank terbuka saat rank-mu naik. Tema spesial terbuka kalau kamu punya bingkainya. Sisanya gratis, terbuka lewat pencapaian.", style = MaterialTheme.typography.bodySmall)
        Section("Bubble chat", "chat", tier, lv.rank, allowNone = false) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
                Column(Modifier.chatFrame(Style.chatOr(tier)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text("Halo semuanya! Ini contoh pesanmu.", fontSize = 14.sp, color = Nn.Tx)
                    Text("12.00", fontSize = 10.sp, color = Nn.Mu, modifier = Modifier.align(Alignment.End))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Section(title: String, kind: String, tier: Int, rank: String, allowNone: Boolean, preview: @Composable () -> Unit) {
    val cur = if (kind == "chat") Style.chat else Style.label
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).padding(bottom = 14.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 16.dp, top = 14.dp))
        preview()
        // semua pilihan terlihat sekaligus (membungkus ke baris berikutnya), tanpa perlu menggeser ke samping
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp), maxItemsInEachRow = 2, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Otomatis", cur < 0, Nn.Gold, Modifier.weight(1f)) { Style.set(kind, -1) }
            for (i in 0 until Sov.COUNT) {
                val open = if (i < 8) i <= tier else Wallet.owned.contains(Sov.shopId(i))
                val name = if (i < 8) Level.ladder[i].name else Wallet.shop.firstOrNull { it.id == Sov.shopId(i) }?.name ?: Sov.shopId(i)
                Chip(name, cur == i, Sov.theme[i].c2, Modifier.weight(1f), locked = !open) { if (open) Style.set(kind, i) }
            }
            if (kind == "chat") for (f in BubbleFeat.entries) { val open = Bubbles.isOpen(f); Chip(f.title, cur == f.index, androidx.compose.ui.graphics.Color(0xFF000000.toInt() or f.edge), Modifier.weight(1f), locked = !open) { if (open) Style.set(kind, f.index) else NnToast.show("${f.need} untuk membuka bubble ini") } }
        }
    }
}

@Composable
private fun Chip(text: String, on: Boolean, dot: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier, locked: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(20.dp)).background(if (on) Nn.Red else Nn.S2).border(1.dp, if (on) Nn.Red else Nn.Line, RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(dot))
        Text(if (locked) "$text · terkunci" else text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (locked) Nn.Mu.copy(alpha = .6f) else if (on) androidx.compose.ui.graphics.Color.White else Nn.Soft, maxLines = 2, modifier = Modifier.weight(1f, fill = false))
    }
}
