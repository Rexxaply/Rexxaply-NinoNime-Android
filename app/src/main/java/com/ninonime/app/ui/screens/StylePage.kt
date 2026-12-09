package com.ninonime.app.ui.screens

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
 * Kostumisasi tampilan chat: bubble, nameplate, dan label rank dipilih terpisah. Tersedia: tema rank yang sudah terlewat, dan tema bingkai toko
 * yang sudah dimiliki (membeli bingkai membuka temanya). "Otomatis" mengikuti rank saat ini.
 */
@Composable
internal fun StylePage() {
    androidx.compose.runtime.LaunchedEffect(Unit) { Style.sync() }
    val pr = Account.profile
    val lv = Level.of(pr?.exp ?: 0, pr?.role.orEmpty())
    val tier = Frames.tierOf(lv.lv)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Pilihanmu tampil di pesanmu sendiri dan di kartu profilmu. Tema rank terbuka seiring naik rank; tema spesial terbuka dengan memiliki bingkainya di toko.", style = MaterialTheme.typography.bodySmall)
        Section("Bubble chat", "chat", tier, lv.rank, allowNone = false) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
                Column(Modifier.chatFrame(Style.chatOr(tier)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text("Halo semuanya! Ini contoh pesanmu.", fontSize = 14.sp, color = Nn.Tx)
                    Text("12.00", fontSize = 10.sp, color = Nn.Mu, modifier = Modifier.align(Alignment.End))
                }
            }
        }
        Section("Nameplate nama", "name", tier, lv.rank, allowNone = false) {
            Box(Modifier.padding(start = 20.dp, top = 14.dp, bottom = 14.dp)) {
                val idx = Style.nameOr(tier)
                val has = Sov.supported && Sov.nameplateRes(idx) != 0
                Text("Kamu", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, modifier = Modifier.nameplate(idx).padding(horizontal = if (has) 10.dp else 0.dp, vertical = if (has) 3.dp else 0.dp))
            }
        }
        Section("Label rank", "label", tier, lv.rank, allowNone = false) {
            Box(Modifier.padding(start = 20.dp, top = 12.dp, bottom = 12.dp)) { RankPlate(lv.rank, Style.labelOr(tier), Modifier.height(26.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Section(title: String, kind: String, tier: Int, rank: String, allowNone: Boolean, preview: @Composable () -> Unit) {
    val cur = when (kind) { "chat" -> Style.chat; "name" -> Style.name; else -> Style.label }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).padding(bottom = 14.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 16.dp, top = 14.dp))
        preview()
        // semua pilihan terlihat sekaligus (membungkus ke baris berikutnya), tanpa perlu menggeser ke samping
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp), maxItemsInEachRow = 2, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Otomatis", cur < 0, Nn.Gold, Modifier.weight(1f)) { Style.set(kind, -1) }
            for (i in 0 until Sov.COUNT) {
                if (kind == "name" && Sov.nameplateRes(i) == 0) continue
                val open = if (i < 8) i <= tier else Wallet.owned.contains(Sov.shopId(i))
                val name = if (i < 8) Level.ladder[i].name else Wallet.shop.firstOrNull { it.id == Sov.shopId(i) }?.name ?: Sov.shopId(i)
                Chip(name, cur == i, Sov.theme[i].c2, Modifier.weight(1f), locked = !open) { if (open) Style.set(kind, i) }
            }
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
