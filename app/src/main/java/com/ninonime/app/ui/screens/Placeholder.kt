package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.ninonime.app.BuildConfig
import com.ninonime.app.ui.nav.Tab
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/** Kartu "Sedang dibangun ulang" (dipakai layar yang belum selesai). */
@Composable
fun BuildingCard(tab: Tab) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Nn.S2), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get(tab.icon), contentDescription = null, tint = Nn.Gold, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f)) {
            Text("Sedang dibangun ulang", style = MaterialTheme.typography.titleSmall)
            Text("NinoNime versi Kotlin · ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Layar sementara untuk tab yang belum dibangun ulang (Jadwal, Cari, Favorit). */
@Composable
fun PlaceholderScreen(tab: Tab) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
        Text(tab.label, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 22.dp))
        Spacer(Modifier.height(24.dp))
        BuildingCard(tab)
        Spacer(Modifier.height(120.dp))
    }
}
