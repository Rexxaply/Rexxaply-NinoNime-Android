package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Dev
import com.ninonime.app.data.PinnedAnn
import com.ninonime.app.data.Supa
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

private const val HIDE_MS = 24L * 3600_000L

/** Pengumuman developer yang tersemat di atas Chat publik. Pengguna bisa menyembunyikannya 24 jam. */
@Composable
internal fun ChatPinBanner() {
    var ann by remember { mutableStateOf<PinnedAnn?>(null) }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val a = runCatching { Dev.pinned() }.getOrNull()
        val until = a?.let { Supa.prefs().getLong("ann_hide_${it.id}", 0L) } ?: 0L
        ann = a?.takeIf { System.currentTimeMillis() > until }
    }
    val a = ann ?: return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp).clip(RoundedCornerShape(14.dp)).background(Nn.Gold.copy(alpha = .12f))
            .clickable { open = !open }.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(NnIcons.get("bell", 2f), null, tint = Nn.Gold, modifier = Modifier.size(18.dp))
        Column(Modifier.weight(1f)) {
            Text("Pengumuman · Developer", fontSize = 10.5.sp, color = Nn.Gold, fontWeight = FontWeight.SemiBold)
            Text(a.title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = if (open) 6 else 1, overflow = TextOverflow.Ellipsis)
            if (open && a.body.isNotBlank()) Text(a.body, fontSize = 12.5.sp, color = Nn.Mu)
        }
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).clickable {
            Supa.prefs().edit().putLong("ann_hide_${a.id}", System.currentTimeMillis() + HIDE_MS).apply(); ann = null
        }, contentAlignment = Alignment.Center) { Icon(NnIcons.get("x", 2f), "Sembunyikan 24 jam", tint = Nn.Mu, modifier = Modifier.size(16.dp)) }
    }
}
