package com.ninonime.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
                u.notes.forEachIndexed { i, n ->
                    if (i > 0) Box(Modifier.padding(vertical = 10.dp).fillMaxWidth().height(.5.dp).background(Color.White.copy(alpha = .08f)))
                    Note(n)
                }
            }
        },
        confirmButton = { NnTextButton(onClick = { Updater.closeWhatsNew() }) { Text("Mengerti") } },
    )
}

/** Satu butir: awalan "Judul:" jadi label kecil emas di atas isi; tanpa awalan, hanya isi. */
@Composable
private fun Note(text: String) {
    val head = text.substringBefore(": ", "").takeIf { it.isNotEmpty() && it.length <= 28 && text.contains(": ") }
    val body = if (head != null) text.substringAfter(": ") else text
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (head != null) Text(head, color = Nn.Gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = .3.sp)
        Text(body, color = Nn.Tx, fontSize = 13.5.sp, lineHeight = 19.sp)
    }
}
