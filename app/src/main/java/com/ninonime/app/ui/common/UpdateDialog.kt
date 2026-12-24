package com.ninonime.app.ui.common

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.AppUpdate
import com.ninonime.app.data.AppUpdate.Stage
import com.ninonime.app.data.UpdateFile
import com.ninonime.app.data.UpdateInfo
import com.ninonime.app.data.Updater
import com.ninonime.app.data.download.Downloads
import com.ninonime.app.data.komik.KomikDownloads
import com.ninonime.app.ui.player.PlayerHost
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.delay

/**
 * Pemberitahuan pembaruan: dialog kecil gaya NinoNime v2 yang naik dari bawah. Di WiFi baru muncul setelah APK-nya selesai diunduh diam-diam,
 * jadi "Perbarui" tinggal memasang. Dibuka dari ketukan notifikasi pembaruan ([Updater.asked]) = langsung tampil. Tidak muncul selagi menonton, Cast, atau ada unduhan. "Nanti" = tertutup (badge di Tentang aplikasi tetap ada).
 * Rilis diperiksa tiap 5 menit selagi aplikasi terbuka.
 */
@Composable
fun UpdatePrompt() {
    val ctx = LocalContext.current
    remember { AppUpdate.opened(ctx) }
    LaunchedEffect(Unit) { while (true) { Updater.check(); delay(5 * 60_000L) } }
    val now = AppUpdate.target
    if (now != null) { UpdateScreen(now); return }
    val u = Updater.offer ?: return
    LaunchedEffect(u) { while (true) { AppUpdate.prepare(u); delay(20_000L) } }      // WiFi bisa baru tersambung belakangan
    if (!Updater.ready || Updater.whatsNew != null) return          // tunggu animasi pembuka selesai (dan catatan versi ditutup)
    if (!Updater.asked && !AppUpdate.canOffer(u)) return
    val busy = PlayerHost.mode != PlayerHost.Mode.HIDDEN || KomikDownloads.active != null || Downloads.jobs.any { it.state == Downloads.St.RUNNING || it.state == Downloads.St.QUEUED }
    if (busy && !Updater.asked) return
    NnAlert(
        onDismissRequest = { Updater.dismiss() },
        kicker = "Pembaruan",
        title = { Text(if (AppUpdate.ready(u)) "Versi ${u.version} siap dipasang" else "Pembaruan tersedia · ${u.version}") },
        text = {
            Text(
                "${u.kind} · kamu memakai ${BuildConfig.VERSION_NAME}. " + when {
                    AppUpdate.ready(u) -> "Sudah diunduh, tinggal sekali ketuk."
                    AppUpdate.load(u) > 0 -> "Ukuran unduhan ${UpdateFile.sizeText(AppUpdate.load(u))}."
                    else -> "Perbarui sekarang untuk fitur dan perbaikan terbaru."
                },
            )
        },
        confirmButton = { NnTextButton(onClick = { AppUpdate.start(u) }) { Text("Perbarui") } },
        dismissButton = { NnTextButton(onClick = { Updater.dismiss() }) { Text("Nanti") } },
    )
}

/** Layar pembaruan: logo terisi mengikuti unduhan, lalu berkilau selagi dipasang. */
@Composable
private fun UpdateScreen(u: UpdateInfo) {
    val ctx = LocalContext.current
    val stage = AppUpdate.stage
    // kembali dari pengaturan izin → langsung lanjut memasang
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val ob = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME && AppUpdate.stage == Stage.PERMISSION && AppUpdate.canInstall()) AppUpdate.retry() }
        owner.lifecycle.addObserver(ob)
        onDispose { owner.lifecycle.removeObserver(ob) }
    }
    val part = if (stage != Stage.DOWNLOAD && stage != Stage.ERROR) 1f else if (AppUpdate.load(u) > 0) (AppUpdate.bytes.toFloat() / AppUpdate.load(u)).coerceIn(0f, 1f) else 0f
    val fill by animateFloatAsState(part, tween(700), label = "isi")
    val loop = rememberInfiniteTransition(label = "gerak")
    val wave by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(2_400, easing = LinearEasing), RepeatMode.Restart), label = "ombak")
    val shine by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(1_500, easing = LinearEasing), RepeatMode.Restart), label = "kilau")
    Dialog({ AppUpdate.close() }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false)) {
        Box(Modifier.fillMaxSize().background(Nn.Bg).navigationBarsPadding().padding(horizontal = 28.dp), contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = 420.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                LogoFill(fill, wave, if (stage == Stage.INSTALL) shine else 0f, Modifier.size(150.dp, 128.dp))
                Text(
                    when (stage) {
                        Stage.DOWNLOAD -> "${(fill * 100).toInt()}%"
                        Stage.INSTALL -> "Memasang…"
                        Stage.PERMISSION -> "Izinkan sekali saja"
                        Stage.CONFIRM -> "Menunggu konfirmasi"
                        Stage.ERROR -> "Belum berhasil"
                    },
                    color = Nn.Tx, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 30.dp),
                )
                Text("${BuildConfig.VERSION_NAME}  →  ${u.version}", color = Nn.Gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                Text(
                    when (stage) {
                        Stage.DOWNLOAD -> "Mengunduh pembaruan" + if (AppUpdate.load(u) > 0) " · ${UpdateFile.sizeText(AppUpdate.load(u))}" else ""
                        Stage.INSTALL -> if (AppUpdate.willNotify()) "Aplikasi akan tertutup sendiri. Setelah selesai muncul pemberitahuan, ketuk untuk memuat ulang." else "Aplikasi akan tertutup sendiri. Tunggu sebentar, lalu buka lagi."
                        Stage.PERMISSION -> "Android perlu izinmu supaya NinoNime bisa memperbarui dirinya. Nyalakan izinnya, lalu kembali ke sini."
                        Stage.CONFIRM -> "Ketuk tombol perbarui atau pasang di layar Android."
                        Stage.ERROR -> AppUpdate.message
                    },
                    color = Nn.Mu, fontSize = 13.5.sp, lineHeight = 20.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp).heightIn(min = 42.dp),
                )
                Column(Modifier.padding(top = 22.dp).height(118.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (stage) {
                        Stage.INSTALL -> Unit
                        Stage.DOWNLOAD -> NnButton("Batal", { AppUpdate.close() }, primary = false)
                        Stage.PERMISSION -> {
                            NnButton("Buka pengaturan", { runCatching { ctx.startActivity(AppUpdate.permissionIntent()) } })
                            NnButton("Nanti", { AppUpdate.close() }, primary = false)
                        }
                        Stage.CONFIRM -> {
                            NnButton("Buka lagi", { AppUpdate.retry() })
                            NnButton("Nanti", { AppUpdate.close() }, primary = false)
                        }
                        Stage.ERROR -> {
                            NnButton("Coba lagi", { AppUpdate.retry() })
                            NnButton("Unduh lewat browser", {
                                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                AppUpdate.close()
                            }, primary = false)
                        }
                    }
                }
            }
        }
    }
}
