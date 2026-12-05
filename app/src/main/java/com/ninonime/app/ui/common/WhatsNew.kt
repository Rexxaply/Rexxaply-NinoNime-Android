package com.ninonime.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Updater
import com.ninonime.app.ui.theme.Nn

/**
 * Catatan versi (gaya NinoNime v2, sekeluarga dengan semua popup lain): dialog kecil datar di bawah layar, tanpa gradasi atau ikon hias.
 * Tampil sekali setelah aplikasi diperbarui, tepat setelah animasi pembuka.
 */
@Composable
fun WhatsNewHost(ready: Boolean) {
    LaunchedEffect(Unit) { Updater.checkWhatsNew() }
    val u = Updater.whatsNew ?: return
    if (!ready) return
    NnAlert(
        onDismissRequest = { Updater.closeWhatsNew() },
        kicker = "Catatan versi",
        title = { Text("Yang baru di ${BuildConfig.VERSION_NAME}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val groups = remember(u) { groupNotes(u.notes) }
                groups.forEachIndexed { i, (label, items) ->
                    if (i > 0) Box(Modifier.padding(vertical = 14.dp).fillMaxWidth().height(.5.dp).background(Color.White.copy(alpha = .08f)))
                    NoteGroup(label, items)
                }
            }
        },
        confirmButton = { NnTextButton(onClick = { Updater.closeWhatsNew() }) { Text("Mengerti") } },
    )
}

/** Kelompokkan catatan per awalan "Judul:". Tanpa awalan atau "Baru" → "Yang baru" (paling atas); "Perbaikan" paling bawah. */
private fun groupNotes(notes: List<String>): List<Pair<String, List<String>>> {
    val map = LinkedHashMap<String, MutableList<String>>()
    for (n in notes) {
        val head = n.substringBefore(": ", "").takeIf { it.isNotEmpty() && it.length <= 28 && n.contains(": ") }
        val body = (if (head != null) n.substringAfter(": ") else n).trim().replaceFirstChar { it.uppercase() }
        val key = when {
            head == null || head.equals("Baru", true) -> "Yang baru"
            head.equals("Perbaikan", true) -> "Perbaikan"
            else -> head
        }
        map.getOrPut(key) { mutableListOf() }.add(body)
    }
    fun rank(k: String) = when (k) { "Yang baru" -> 0; "Perbaikan" -> 2; else -> 1 }
    return map.entries.sortedBy { rank(it.key) }.map { it.key to it.value }
}

/** Satu kelompok: penanda batang + judul berwarna, lalu butir bertitik. "Yang baru" emas, "Perbaikan" merah. */
@Composable
private fun NoteGroup(label: String, items: List<String>) {
    val tint = if (label == "Perbaikan") Nn.RedT else Nn.Gold
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.width(3.dp).height(16.dp).clip(RoundedCornerShape(2.dp)).background(tint))
        Text(label, color = tint, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        for (t in items) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.padding(top = 8.dp).size(5.dp).clip(CircleShape).background(tint.copy(alpha = .85f)))
            Text(t, color = Nn.Tx, fontSize = 13.5.sp, lineHeight = 19.sp, modifier = Modifier.weight(1f))
        }
    }
}
