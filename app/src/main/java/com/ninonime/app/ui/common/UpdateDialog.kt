package com.ninonime.app.ui.common

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Updater
import com.ninonime.app.ui.theme.Nn

/** Pop-up "Pembaruan tersedia": Unduh membuka APK terbaru di peramban; Nanti menutup untuk sesi ini; Lewati menyembunyikan versi ini. */
@Composable
fun UpdatePrompt() {
    LaunchedEffect(Unit) { Updater.check() }
    val u = Updater.offer ?: return
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = { Updater.dismiss(false) }, containerColor = Nn.S2,
        title = { Text("Pembaruan tersedia", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column {
                Text("Versi ${u.version} sudah terbit (kamu memakai ${BuildConfig.VERSION_NAME}).", style = MaterialTheme.typography.bodyMedium)
                if (u.note.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(u.note, style = MaterialTheme.typography.bodySmall, color = Nn.Mu)
                }
                Spacer(Modifier.height(8.dp))
                Text("Setelah terunduh, buka berkasnya untuk memasang. Akunmu tetap tersimpan.", style = MaterialTheme.typography.bodySmall, color = Nn.Mu)
            }
        },
        dismissButton = {
            Column {
                TextButton({ Updater.dismiss(false) }) { Text("Nanti", color = Nn.Mu) }
                TextButton({ Updater.dismiss(true) }) { Text("Lewati versi ini", color = Nn.Mu) }
            }
        },
        confirmButton = {
            TextButton({
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                Updater.dismiss(false)
            }) { Text("Unduh", color = Nn.Gold) }
        },
    )
}

