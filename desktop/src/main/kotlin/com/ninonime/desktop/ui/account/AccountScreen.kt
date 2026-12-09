package com.ninonime.desktop.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.theme.NinoColors
import com.ninonime.desktop.ui.common.SectionTitle

/** Placeholder Fase 1: profil tamu + info aplikasi. Akun sungguhan menyusul. */
@Composable
fun AccountScreen() {
    Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionTitle("Akun / Pengaturan")
        Card {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(56.dp).clip(CircleShape).background(NinoColors.Accent.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                    Text("T", color = NinoColors.TextPrimary, style = MaterialTheme.typography.titleLarge)
                }
                Column {
                    Text("Tamu", color = NinoColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
                    Text("Belum masuk", color = NinoColors.TextMuted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Card {
            Text("Pintasan keyboard", color = NinoColors.TextPrimary, style = MaterialTheme.typography.titleSmall)
            Text("Ctrl+K  cari   •   Ctrl+B  sidebar   •   Esc / Alt+←  kembali   •   Tab / panah  pindah fokus   •   Enter  buka", color = NinoColors.TextMuted, style = MaterialTheme.typography.bodySmall)
        }
        Card {
            Text("Tentang", color = NinoColors.TextPrimary, style = MaterialTheme.typography.titleSmall)
            Text("NinoNime Desktop 1.4.0 — pratinjau UI (data contoh)", color = NinoColors.TextMuted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Card(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier.widthIn(max = 640.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(NinoColors.Surface).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content,
    )
}
