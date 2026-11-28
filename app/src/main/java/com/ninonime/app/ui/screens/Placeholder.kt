package com.ninonime.app.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.ninonime.app.BuildConfig
import com.ninonime.app.R
import com.ninonime.app.ui.nav.Tab
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/**
 * Layar sementara tiap tab (kerangka tahap 0). Diganti layar asli bertahap:
 * login & keypass → Beranda → info anime → Jadwal → Cari → Favorit → Akun → pemutar (ExoPlayer).
 */
@Composable
fun PlaceholderScreen(tab: Tab) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        if (tab == Tab.Home) {
            Image(painterResource(R.drawable.logo), contentDescription = "NinoNime", modifier = Modifier.padding(top = 14.dp).height(34.dp))
            Spacer(Modifier.height(22.dp))
            Text(
                buildAnnotatedString {
                    append("Mau nonton apa ")
                    withStyle(SpanStyle(color = Nn.Gold)) { append("hari ini") }
                    append("?")
                },
                style = MaterialTheme.typography.displaySmall,
            )
        } else {
            Text(tab.label, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 22.dp))
        }
        Spacer(Modifier.height(24.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Nn.S1)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Nn.S2), contentAlignment = Alignment.Center) {
                Icon(NnIcons.get(tab.icon), contentDescription = null, tint = Nn.Gold, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("Sedang dibangun ulang", style = MaterialTheme.typography.titleSmall)
                Text("NinoNime versi Kotlin · ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(120.dp))
    }
}
