package com.ninonime.app.ui.screens

import com.ninonime.app.ui.common.NnAlert
import com.ninonime.app.ui.common.NnTextButton

import android.widget.Toast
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Account
import com.ninonime.app.data.Supa
import com.ninonime.app.data.Updater
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

/** Akun: kartu profil + Level/Rank/EXP, panel developer (admin), keypass, tampilan tablet, backup/pulihkan, keluar. */
@Composable
fun AkunScreen(onKeypass: () -> Unit = {}, onAdmin: () -> Unit = {}) {
    val page = AkunStore.page
    // posisi gulir disimpan di sini (tetap tersusun saat halaman turunan dibuka), jadi kembali dari halaman dalam tidak lompat ke atas
    val scroll = androidx.compose.foundation.rememberScrollState()
    if (page != null) AkunPage(page, onKeypass) else AkunHome(onAdmin, scroll)
}

@Composable
private fun AkunHome(onAdmin: () -> Unit, scroll: androidx.compose.foundation.ScrollState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var askOut by remember { mutableStateOf(false) }
    val clip = LocalClipboardManager.current
    val openTab = com.ninonime.app.ui.common.LocalOpenTab.current
    androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { com.ninonime.app.data.Wallet.refresh() } }

    Column(Modifier.fillMaxSize().verticalScroll(scroll).statusBarsPadding().padding(horizontal = 20.dp)) {
        Text("Akun", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 22.dp, bottom = 18.dp))
        ProfileCard { openTab("profile/me") }
        LaunchedEffect(Unit) { runCatching { com.ninonime.app.data.ShopNews.refresh() } }
        Section("Akun")
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1)) {
            KpRow("user", Nn.Gold, "Akun", "Email · password · keypass · konten 18+") { AkunStore.page = "akun" }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
            KpRow("tv", Nn.Gold, "Masuk di PC", "Pindai kode QR di NinoNime PC, tanpa password") { AkunStore.page = "pc" }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
            KpRow("star", Nn.Gold, "Store", "Bundle · dekorasi profil · bingkai · ${com.ninonime.app.data.Wallet.coins} koin", tag = if (com.ninonime.app.data.ShopNews.hasNew) "NEW" else null) { AkunStore.page = "store" }
        }
        if (Account.isAdmin) {
            Section("Developer")
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).clickable { onAdmin() }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(NnIcons.get("shield", 2f), null, tint = Nn.Gold, modifier = Modifier.size(20.dp))
                Column(Modifier.weight(1f)) {
                    Text("Panel developer", style = MaterialTheme.typography.titleSmall)
                    Text("Keypass · kunci bot WhatsApp", style = MaterialTheme.typography.bodySmall)
                }
                Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
            }
        }
        Section("Tontonanmu")
        val openTab = com.ninonime.app.ui.common.LocalOpenTab.current
        com.ninonime.app.data.WatchHistory.ensure()
        val lvi = com.ninonime.app.data.Level.of(Account.profile?.exp ?: 0, Account.profile?.role.orEmpty())
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1)) {
            KpRow("star", Nn.Gold, "Level & Rank", "${lvi.rank} · Lv ${lvi.lv} · dari akun Ninokuu") { AkunStore.page = "level" }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
            KpRow("cal", Nn.Gold, "Rekap tontonan", "Mingguan · bulanan · tahunan · bagikan sebagai gambar") { AkunStore.recapBack = null; AkunStore.page = "recap" }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
            KpRow("clock", Nn.Gold, "Riwayat tonton", "${com.ninonime.app.data.WatchHistory.shown.size} anime · di HP ini") { FavStore.tab = 1; openTab("favorit") }
        }
        if (com.ninonime.app.ui.nav.isTablet()) {
        Section("Tampilan")
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Letak bilah navigasi", style = MaterialTheme.typography.titleSmall)
            Text("Bawaan di bawah. Di tablet bisa dipindah ke kanan atau kiri layar.", style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (o in com.ninonime.app.ui.nav.NavPos.entries) {
                    val on = com.ninonime.app.ui.nav.NavPrefs.pos == o
                    Text(
                        o.label, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) Nn.RedT else Nn.Soft, maxLines = 1,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) Color(0x29E0242B) else Nn.S2)
                            .clickable { com.ninonime.app.ui.nav.NavPrefs.set(o) }.padding(vertical = 10.dp),
                    )
                }
            }
        }
        }
        DataSection()
        Section("Dukungan")
        TrakteerCard()
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1)) {
            KpRow("info", Nn.Gold, "Tentang aplikasi",
                Updater.latest?.let { "Pembaruan ${it.version} tersedia · kamu memakai ${BuildConfig.VERSION_NAME}" } ?: "Versi ${BuildConfig.VERSION_NAME} · periksa pembaruan",
                badge = Updater.latest != null) { AkunStore.page = "about" }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
            KpRow("shield", Nn.Gold, "Kebijakan privasi", "") { AkunStore.page = "privacy" }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
            KpRow("doc", Nn.Gold, "Ketentuan pengguna", "") { AkunStore.page = "terms" }
        }
        Section("Sesi")
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).clickable { askOut = true }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(NnIcons.get("out", 2f), null, tint = Nn.RedT, modifier = Modifier.size(20.dp))
            Text("Keluar", style = MaterialTheme.typography.titleSmall, color = Nn.RedT)
        }
        Text("NinoNime versi ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().padding(top = 22.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(130.dp))
    }
    if (askOut) NnAlert(
        iconName = "out",
        onDismissRequest = { askOut = false }, containerColor = Nn.S2,
        title = { Text("Keluar dari akun?", style = MaterialTheme.typography.titleMedium) },
        dismissButton = { NnTextButton({ askOut = false }) { Text("Batal") } },
        confirmButton = { NnTextButton({ askOut = false; scope.launch { AkunStore.page = null; com.ninonime.app.data.Push.unregister(); Account.signOut(); com.ninonime.app.ui.common.NnToast.show("Kamu sudah keluar") } }) { Text("Keluar") } },
    )
}

@Composable
private fun Section(t: String) {
    Text(t.uppercase(), style = MaterialTheme.typography.labelSmall, color = Nn.Mu, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp), letterSpacing = 1.2.sp)
}


@Composable
private fun KpRow(icon: String, tint: Color, title: String, sub: String, danger: Boolean = false, badge: Boolean = false, tag: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(NnIcons.get(icon, 2f), null, tint = tint, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (danger) Nn.RedT else Nn.Tx)
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = if (badge) Nn.RedT else Color.Unspecified)
        }
        if (tag != null) Text(tag, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, letterSpacing = .6.sp,
            modifier = Modifier.clip(CircleShape).background(Nn.Red).padding(horizontal = 8.dp, vertical = 3.dp))
        if (badge) Text("BARU", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, letterSpacing = .6.sp,
            modifier = Modifier.clip(CircleShape).background(Nn.Red).padding(horizontal = 8.dp, vertical = 3.dp))
        if (!danger) Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun SqBtn(icon: String, tint: Color, onClick: () -> Unit) {
    Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(NnIcons.get(icon, 2f), null, tint = tint, modifier = Modifier.size(19.dp))
    }
}

/**
 * Sakelar "Tampilkan Konten 18+": menyala → Folder 18+ di Beranda & 18+ di New Update; mati → semua jejak 18+ hilang.
 * Terkunci (disabled, mati) sampai developer memberi izin lewat Panel developer memakai UID akun ini.
 */
@Composable
internal fun MatureToggleRow() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val unlocked = com.ninonime.app.data.MatureMode.unlocked
    val on = com.ninonime.app.data.MatureMode.show && unlocked
    val loggedIn = Supa.session != null
    var busy by remember { mutableStateOf(false) }
    // buka halaman Akun → cek izin terbaru (mis. developer baru mengaktifkan / mencabut)
    LaunchedEffect(loggedIn) { com.ninonime.app.data.MatureMode.syncAccess() }

    fun contact() {
        if (!loggedIn) { com.ninonime.app.ui.common.NnToast.show("Masuk dulu supaya kode verifikasi bisa dibuat"); return }
        if (busy) return
        scope.launch {
            busy = true
            // kode sekali pakai (15 menit), bukan ID Account permanen
            val res = com.ninonime.app.data.MatureMode.botCode()
            busy = false
            val code = res.getOrElse { e -> com.ninonime.app.ui.common.NnToast.show(e.message ?: "Kode belum bisa dibuat. Coba lagi."); return@launch }
            val text = java.net.URLEncoder.encode("Verifikasi toggle 18+\nKode : ```$code```\n\n> ⚠️ Langsung kirim dalam 15 menit, jangan di hapus", "UTF-8").replace("+", "%20")
            val ok = runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://wa.me/6285190814446?text=$text"))) }.isSuccess
            if (!ok) com.ninonime.app.ui.common.NnToast.show("WhatsApp atau browser tidak tersedia. Kirim pesan ke bot di 6285190814446.")
        }
    }

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1)) {
        Row(
            Modifier.fillMaxWidth().then(if (unlocked) Modifier.clickable { com.ninonime.app.data.MatureMode.set(!on) } else Modifier).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(NnIcons.get("lock", 2f), null, tint = if (unlocked) Nn.Gold else Nn.Mu, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text("Tampilkan Konten 18+", style = MaterialTheme.typography.titleSmall)
                Text("Folder 18+ di Beranda dan judul 18+ di New Update. Usia dikonfirmasi tiap kali aplikasi dibuka.", style = MaterialTheme.typography.bodySmall)
            }
            androidx.compose.material3.Switch(
                checked = on, onCheckedChange = { com.ninonime.app.data.MatureMode.set(it) }, enabled = unlocked,
                colors = androidx.compose.material3.SwitchDefaults.colors(
                    checkedTrackColor = Nn.Gold, checkedThumbColor = Nn.Bg, uncheckedTrackColor = Nn.S2, uncheckedThumbColor = Nn.Mu, uncheckedBorderColor = Nn.Line,
                ),
            )
        }
        if (!unlocked) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Hubungi developer untuk mengaktifkan toggle ini", style = MaterialTheme.typography.bodySmall)
                    if (!loggedIn) Text("Masuk dulu agar UID kamu tersedia.", style = MaterialTheme.typography.bodySmall, color = Nn.Mu)
                }
                NnTextButton(onClick = { contact() }, enabled = !busy) { Text("Hubungi") }
            }
        }
    }
}
