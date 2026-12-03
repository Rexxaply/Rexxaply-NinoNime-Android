package com.ninonime.app.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Updater
import com.ninonime.app.ui.theme.Nn

/** Catatan versi: tampil sekali setelah aplikasi selesai diperbarui, tepat setelah animasi pembuka. */
@Composable
fun WhatsNewHost(ready: Boolean) {
    LaunchedEffect(Unit) { Updater.checkWhatsNew() }
    val u = Updater.whatsNew ?: return
    if (!ready) return
    AlertDialog(
        onDismissRequest = { Updater.closeWhatsNew() }, containerColor = Nn.S2,
        title = { Text("Yang baru di ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier) {
                u.notes.forEach { Text("•  $it", color = Nn.Soft, fontSize = 13.5.sp) }
            }
        },
        confirmButton = { TextButton({ Updater.closeWhatsNew() }) { Text("Mengerti", color = Nn.RedT) } },
    )
}
