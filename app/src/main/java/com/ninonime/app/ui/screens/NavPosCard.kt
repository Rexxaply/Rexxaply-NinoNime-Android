package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.nav.NavPos
import com.ninonime.app.ui.nav.NavPrefs
import com.ninonime.app.ui.theme.Nn

/** Pilihan letak bilah navigasi di tablet; satu pilihan untuk NinoNime dan Ninokuu. */
@Composable
internal fun NavPosCard() = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text("Letak bilah navigasi", style = MaterialTheme.typography.titleSmall)
    Text("Bawaan di bawah. Di tablet bisa dipindah ke kanan atau kiri layar.", style = MaterialTheme.typography.bodySmall)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (o in NavPos.entries) {
            val on = NavPrefs.pos == o
            Text(
                o.label, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) Nn.RedT else Nn.Soft, maxLines = 1, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) Color(0x29E0242B) else Nn.S2).clickable { NavPrefs.set(o) }.padding(vertical = 10.dp),
            )
        }
    }
}
