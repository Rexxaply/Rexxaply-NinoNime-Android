package com.ninonime.app.ui.komik

import android.content.Intent
import android.provider.Settings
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Account
import com.ninonime.app.data.Exp
import com.ninonime.app.data.Level
import androidx.compose.foundation.combinedClickable
import com.ninonime.app.data.Push
import com.ninonime.app.data.Wallet
import com.ninonime.app.data.komik.KomikDownloads
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.common.NnAlert
import com.ninonime.app.ui.common.NnTextButton
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.screens.AkunPage
import com.ninonime.app.ui.screens.AkunStore
import com.ninonime.app.ui.screens.ProfileCard
import com.ninonime.app.ui.screens.TrakteerCard
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.launch

/**
 * Tab "Lainnya" Mode Baca (susunan Ninokuu). Kartu profil (avatar + bingkai + rank), Akun, Level & Rank, dan Traktir memakai
 * komponen native NinoNime; layar Akun Mode Tonton tidak diubah. Halaman turunan dibuka lewat [AkunStore.page]
 * (nilai "k-…" = halaman Mode Baca di KomikPages.kt; selain itu halaman Akun NinoNime), jadi bilah bawah tetap tersembunyi.
 */
@Composable
fun KomikMore(onAdmin: () -> Unit, onKeypass: () -> Unit) {
    val page = AkunStore.page
    val scroll = rememberScrollState()
    when {
        page == null -> MoreHome(onAdmin, scroll)
        page == "k-about" -> AkunPage("about", onKeypass)
        page.startsWith("k-") -> KomikSubPage(page) { AkunStore.page = null }
        else -> AkunPage(page, onKeypass)
    }
}

@Composable
private fun MoreHome(onAdmin: () -> Unit, scroll: androidx.compose.foundation.ScrollState) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val openTab = LocalOpenTab.current
    var askOut by remember { mutableStateOf(false) }
    var askCache by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        runCatching { Wallet.refresh() }
        runCatching { Exp.refresh() }
        runCatching { com.ninonime.app.data.komik.KomikLibrary.refresh() }
        runCatching { com.ninonime.app.data.ShopNews.refresh() }
    }
    val lvi = Level.of(Account.profile?.exp ?: 0, Account.profile?.role.orEmpty())
    val streak = Exp.daily?.streak ?: 0
    val notifOn = remember { NotificationManagerCompat.from(ctx).areNotificationsEnabled() }
    var cacheMb by remember { mutableStateOf(cacheBytes(ctx) / 1_048_576.0) }

    Column(Modifier.fillMaxSize().verticalScroll(scroll).statusBarsPadding().padding(horizontal = 20.dp)) {
        Text("Lainnya", color = Nn.Tx, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 22.dp, bottom = 18.dp))
        ProfileCard { openTab("profile/me") }
        MoreSection("Akun")
        Group { MoreRow("user", "Akun", "Foto profil · nama tampilan · email · password") { AkunStore.page = "akun" } }
        if (Account.isAdmin) {
            MoreSection("Developer")
            Group { MoreRow("shield", "Panel developer", "Moderasi, pengumuman, statistik", onClick = onAdmin) }
        }
        MoreSection("Bacaanmu")
        val dl = KomikDownloads.active
        val dlSub = when {
            dl != null -> "Mengunduh ${dl.title} · ${(dl.percent * 100).toInt()}%"
            KomikDownloads.doneNote != null -> KomikDownloads.doneNote.orEmpty()
            else -> "${KomikDownloads.saved.size} file tersimpan"
        }
        Group {
            MoreRow("star", "Level & Rank", "${lvi.rank} · Lv ${lvi.lv}" + if (streak > 0) " · 🔥 $streak hari" else "") { AkunStore.page = "level" }
            Divider()
            MoreRow("star", "Store", "Bundle · dekorasi profil · bingkai · ${com.ninonime.app.data.Wallet.coins} koin", tag = if (com.ninonime.app.data.ShopNews.hasNew) "NEW" else null) { AkunStore.page = "store" }
            Divider()
            MoreRow("chart", "Rekap bacaan", "7 & 30 hari · bagikan sebagai gambar") { AkunStore.page = "k-recap" }
            Divider()
            MoreRow("download", "Unduhan", dlSub) { KomikFavState.sub = "unduhan"; openTab("k-favorit") }
            Divider()
            val histCount = com.ninonime.app.data.komik.KomikLibrary.hist.size
            val histSub = when {
                com.ninonime.app.data.Supa.session == null -> "Masuk untuk menyinkronkan riwayat baca"
                !com.ninonime.app.data.komik.KomikLibrary.loaded && com.ninonime.app.data.komik.KomikLibrary.loading -> "Memuat riwayat…"
                histCount > 0 -> "$histCount komik"
                else -> "Belum ada riwayat"
            }
            MoreRow("clock", "Riwayat bacaan", histSub) { KomikFavState.sub = "riwayat"; openTab("k-favorit") }
            Divider()
            MoreRow("sliders", "Pengaturan", "Mode baca · gulir otomatis · tampilan layar · efek avatar") { AkunStore.page = "k-settings" }
        }
        if (com.ninonime.app.ui.nav.isTablet()) {
            MoreSection("Tampilan")
            com.ninonime.app.ui.screens.NavPosCard()
        }
        MoreSection("Data & penyimpanan")
        Group {
            MoreRow("cloud", "Backup data offline", "Simpan koleksi, riwayat, dan pengaturan ke file") { AkunStore.page = "k-backup" }
            Divider()
            MoreRow("refresh", "Pulihkan data", "Dari file backup") { AkunStore.page = "k-restore" }
            Divider()
            MoreRow("import", "Impor dari aplikasi lain", "Koleksi & riwayat dari backup BacaKomik") { AkunStore.page = "k-import" }
            Divider()
            MoreRow("trash", "Bersihkan cache", (if (cacheMb < 0.05) "Cache kosong" else "±${"%.0f".format(cacheMb)} MB di HP") + " · gambar sampul & halaman") { cacheMb = cacheBytes(ctx) / 1_048_576.0; askCache = true }
        }
        MoreSection("Traktir Ninokuu")
        TrakteerCard(app = "Ninokuu")
        MoreSection("Dukungan")
        Group {
            MoreRow("bell", "Notifikasi HP", if (notifOn) "Aktif · ketuk untuk kirim tes · tahan untuk pengaturan" else "Mati · ketuk untuk mengaktifkan", onLongClick = {
                runCatching { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }) {
                // aktif → kirim satu notifikasi tes lokal (pop-up); mati / izin belum ada → buka pengaturan notifikasi HP
                if (Push.canPost(ctx) && NotificationManagerCompat.from(ctx).areNotificationsEnabled()) {
                    Push.show(ctx, "Tes notifikasi", "Notifikasi HP berfungsi. Pop-up ini hanya tes.", 0, "test")
                    NnToast.show("Notifikasi tes dikirim")
                } else {
                    runCatching { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }
            Divider()
            MoreRow(
                "info", "Tentang aplikasi",
                com.ninonime.app.data.Updater.latest?.let { "Pembaruan ${it.version} tersedia · kamu memakai ${BuildConfig.VERSION_NAME}" } ?: "Versi ${BuildConfig.VERSION_NAME} · cek pembaruan",
            ) { AkunStore.page = "about" }
            Divider()
            MoreRow("shield", "Kebijakan privasi", "") { AkunStore.page = "k-privacy" }
            Divider()
            MoreRow("doc", "Ketentuan pengguna", "") { AkunStore.page = "k-terms" }
        }
        Spacer(Modifier.height(12.dp))
        Group {
            Row(
                Modifier.fillMaxWidth().clickable { askOut = true }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(KomikIcons.get("out"), null, tint = Nn.RedT, modifier = Modifier.size(20.dp))
                Text("Keluar", style = MaterialTheme.typography.titleSmall, color = Nn.RedT)
            }
        }
        Text("Ninokuu di NinoNime · versi ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().padding(top = 22.dp), textAlign = TextAlign.Center)
        Spacer(Modifier.height(130.dp))
    }
    if (askOut) NnAlert(
        iconName = "out", onDismissRequest = { askOut = false }, containerColor = Nn.S2,
        title = { Text("Keluar dari akun?", style = MaterialTheme.typography.titleMedium) },
        dismissButton = { NnTextButton({ askOut = false }) { Text("Batal") } },
        confirmButton = { NnTextButton({ askOut = false; scope.launch { AkunStore.page = null; Push.unregister(); Account.signOut(); NnToast.show("Kamu sudah keluar") } }) { Text("Keluar") } },
    )
    if (askCache) com.ninonime.app.ui.screens.CacheDialog(onClose = { askCache = false; cacheMb = cacheBytes(ctx) / 1_048_576.0 }, komik = true)
}

private fun cacheBytes(ctx: android.content.Context): Long = coil.Coil.imageLoader(ctx).diskCache?.size ?: 0L
private suspend fun clearImageCache(ctx: android.content.Context) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    val l = coil.Coil.imageLoader(ctx); l.memoryCache?.clear(); l.diskCache?.clear()
}

@Composable
internal fun MoreSection(t: String) {
    Text(t.uppercase(), style = MaterialTheme.typography.labelSmall, color = Nn.Mu, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp), letterSpacing = 1.2.sp)
}

@Composable
internal fun Group(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1)) { content() }
}

@Composable
internal fun Divider() { Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line)) }

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
internal fun MoreRow(icon: String, title: String, sub: String, onLongClick: (() -> Unit)? = null, tag: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().then(if (onLongClick != null) Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick) else Modifier.clickable(onClick = onClick)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(KomikIcons.get(icon), null, tint = Nn.Gold, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, maxLines = 2)
        }
        if (tag != null) Text(tag, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, letterSpacing = .6.sp,
            modifier = Modifier.clip(CircleShape).background(Nn.Red).padding(horizontal = 8.dp, vertical = 3.dp))
        Icon(KomikIcons.get("chev"), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
    }
}
