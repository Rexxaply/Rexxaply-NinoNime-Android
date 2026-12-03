package com.ninonime.app.ui.common

import android.content.Intent
import android.net.Uri
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Updater
import kotlinx.coroutines.delay

/**
 * Pemberitahuan pembaruan: dialog kecil gaya NinoNime v2 yang naik dari bawah (sama dengan popup lain), tampil sampai ditutup.
 * "Perbarui" = ke halaman unduhan; "Nanti" / ketuk di luar = tertutup (badge di Tentang aplikasi tetap ada).
 * Rilis diperiksa tiap 5 menit selagi aplikasi terbuka.
 */
@Composable
fun UpdatePrompt() {
    LaunchedEffect(Unit) { while (true) { Updater.check(); delay(5 * 60_000L) } }
    val u = Updater.offer ?: return
    if (!Updater.ready || Updater.whatsNew != null) return          // tunggu animasi pembuka selesai (dan catatan versi ditutup)
    val ctx = LocalContext.current
    NnAlert(
        onDismissRequest = { Updater.dismiss() },
        kicker = "Pembaruan",
        title = { Text("Pembaruan tersedia · ${u.version}") },
        text = { Text("${u.kind} · kamu memakai ${BuildConfig.VERSION_NAME}. Perbarui sekarang untuk fitur dan perbaikan terbaru.") },
        confirmButton = {
            NnTextButton(onClick = {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                Updater.dismiss()
            }) { Text("Perbarui") }
        },
        dismissButton = { NnTextButton(onClick = { Updater.dismiss() }) { Text("Nanti") } },
    )
}
