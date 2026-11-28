package com.ninonime.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Account
import com.ninonime.app.data.Supa
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

/** Akun (sementara): kartu profil, keypass, keluar. Halaman lengkap (level/rank, backup, panel developer) di tahap 5. */
@Composable
fun AkunScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var askOut by remember { mutableStateOf(false) }
    var showKp by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
        Text("Akun", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 22.dp, bottom = 18.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Nn.S1).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(Nn.S2), contentAlignment = Alignment.Center) {
                Text(Account.displayName.take(1).uppercase(), color = Nn.Gold, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            }
            Column(Modifier.weight(1f)) {
                Text(Account.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text(listOfNotNull(Account.username?.let { "@$it" }, Supa.session?.email).joinToString(" · "), style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
        }
        Section("Keypass")
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).clickable { showKp = !showKp }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(NnIcons.get("key", 2f), null, tint = Nn.Gold, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text("Keypass NinoNime", style = MaterialTheme.typography.titleSmall)
                val kp = Account.keypass
                Text(if (kp.isEmpty()) "Belum ada" else if (showKp) kp else kp.replace(Regex("[A-Z0-9]"), "•"), style = MaterialTheme.typography.bodySmall)
            }
            Icon(NnIcons.get("eye"), null, tint = if (showKp) Nn.Gold else Nn.Mu, modifier = Modifier.size(20.dp))
        }
        Section("Sesi")
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).clickable { askOut = true }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(NnIcons.get("out", 2f), null, tint = Nn.RedT, modifier = Modifier.size(20.dp))
            Text("Keluar", style = MaterialTheme.typography.titleSmall, color = Nn.RedT)
        }
        Text("NinoNime versi ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().padding(top = 22.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(130.dp))
    }
    if (askOut) AlertDialog(
        onDismissRequest = { askOut = false }, containerColor = Nn.S2,
        title = { Text("Keluar dari akun?", style = MaterialTheme.typography.titleMedium) },
        dismissButton = { TextButton({ askOut = false }) { Text("Batal", color = Nn.Mu) } },
        confirmButton = { TextButton({ askOut = false; scope.launch { Account.signOut(); Toast.makeText(ctx, "Kamu sudah keluar", Toast.LENGTH_SHORT).show() } }) { Text("Keluar", color = Nn.RedT) } },
    )
}

@Composable
private fun Section(t: String) {
    Text(t.uppercase(), style = MaterialTheme.typography.labelSmall, color = Nn.Mu, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp), letterSpacing = 1.2.sp)
}

