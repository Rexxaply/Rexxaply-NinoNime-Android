package com.ninonime.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

internal const val TRAKTEER_URL = "https://trakteer.id/reza-rexxa/gift"
private val TkBrush = Brush.linearGradient(listOf(Color(0xFFF2B33D), Color(0xFFE0242B)))

/** Kartu dukungan Trakteer (sama seperti Ninokuu): ketuk → lembar penjelasan → buka Trakteer di browser. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrakteerCard(app: String = "NinoNime") {
    var open by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Color(0x4DE0242B), Color(0x29F2B33D))))
            .clickable { open = true }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(TkBrush), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("gift", 2f), null, tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Traktir $app", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text("Gratis & tanpa iklan berkat dukunganmu. Kirim hadiah kecil lewat Trakteer.", fontSize = 12.5.sp, lineHeight = 17.sp, color = Nn.Mu)
        }
        Icon(NnIcons.get("chev", 2.4f), null, tint = Nn.Gold, modifier = Modifier.size(18.dp))
    }
    if (open) ModalBottomSheet(
        onDismissRequest = { open = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1A1D29), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 6.dp).size(width = 44.dp, height = 5.dp).clip(CircleShape).background(Color(0xFF3A3F52))) },
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(68.dp).clip(RoundedCornerShape(22.dp)).background(TkBrush), contentAlignment = Alignment.Center) {
                Icon(NnIcons.get("gift", 1.8f), null, tint = Color.White, modifier = Modifier.size(34.dp))
            }
            Text("Dukung $app", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
            Text("$app tetap gratis & tanpa iklan. Hadiahmu membantu:", style = MaterialTheme.typography.bodyMedium, color = Nn.Mu, textAlign = TextAlign.Center)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x0AFFFFFF)).padding(6.dp)) {
                TkItem("cloud", "Biaya server", "supaya nonton, chat, & notifikasi tetap lancar")
                TkItem("star", "Fitur baru", "update rutin & perbaikan bug lebih cepat")
                TkItem("heart", "Semangat developer", "setiap dukungan sangat berarti, terima kasih!")
            }
            Text("Dibuka di Trakteer (trakteer.id) · pembayaran diurus langsung oleh Trakteer", style = MaterialTheme.typography.bodySmall, color = Nn.Mu, textAlign = TextAlign.Center)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Nn.S2).clickable { open = false }.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                    Text("Nanti", fontWeight = FontWeight.SemiBold, color = Nn.Mu)
                }
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFFE0242B), Color(0xFFF05A2A))))
                        .clickable {
                            open = false
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TRAKTEER_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }.padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(NnIcons.get("gift", 2f), null, tint = Color.White, modifier = Modifier.size(17.dp))
                    Text("  Kirim hadiah", fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun TkItem(icon: String, title: String, sub: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(NnIcons.get(icon, 2f), null, tint = Nn.Gold, modifier = Modifier.size(20.dp))
        Column {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, fontSize = 12.sp, color = Nn.Mu)
        }
    }
}
