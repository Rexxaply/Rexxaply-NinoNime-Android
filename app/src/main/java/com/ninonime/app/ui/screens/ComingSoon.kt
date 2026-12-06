package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/** Badge kecil "COMING SOON" (merah). */
@Composable
private fun SoonBadge(modifier: Modifier = Modifier) = Text(
    "COMING SOON", fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp, color = Color.White, maxLines = 1, softWrap = false,
    modifier = modifier.clip(CircleShape).background(Nn.Red).padding(horizontal = 9.dp, vertical = 3.dp),
)

/**
 * Teaser Drama & Film di Beranda build global (gerbang [com.ninonime.app.data.source.drama.DramaConfig.RELEASED] = false).
 * Hanya tampilan: tidak bisa dibuka, tidak memanggil sumber maupun data contoh.
 */
@Composable
fun ComingSoonCard(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 6.dp).clip(shape)
            .background(Brush.linearGradient(listOf(Nn.S2, Nn.S1))).border(1.dp, Nn.Line, shape).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Nn.Red.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("lock", 2f), null, tint = Nn.RedT, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Drama & Film", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, maxLines = 1)
                SoonBadge()
            }
            Text("Segera hadir untuk pengguna global", fontSize = 12.5.sp, color = Nn.Mu, maxLines = 2)
        }
    }
}

/** Isi "Coming Soon" untuk ruang kosong (mis. tab Drama di Cari). */
@Composable
fun ComingSoonPane(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(Nn.Red.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("lock", 2f), null, tint = Nn.RedT, modifier = Modifier.size(28.dp))
        }
        SoonBadge(Modifier.padding(top = 16.dp))
        Text("Drama & Film", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
        Text("Segera hadir untuk pengguna global.", fontSize = 13.sp, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Layar penuh "Coming Soon" dengan tombol kembali: dipakai penjaga rute Drama dan Detail Drama di build global. */
@Composable
fun ComingSoonScreen(onBack: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Nn.Bg)) {
        Box(
            Modifier.statusBarsPadding().padding(10.dp).size(42.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S1).clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) { Icon(NnIcons.get("back", 2f), "Kembali", tint = Nn.Tx, modifier = Modifier.size(22.dp)) }
        ComingSoonPane(Modifier.align(Alignment.Center))
    }
}
