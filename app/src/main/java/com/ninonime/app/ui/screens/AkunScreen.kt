package com.ninonime.app.ui.screens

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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

    Column(Modifier.fillMaxSize().verticalScroll(scroll).statusBarsPadding().padding(horizontal = 20.dp)) {
        Text("Akun", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 22.dp, bottom = 18.dp))
        ProfileCard { AkunStore.page = "level" }
        Section("Akun")
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1)) {
            KpRow("user", Nn.Gold, "Akun", "Username · email · password") { AkunStore.page = "akun" }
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
            KpRow("clock", Nn.Gold, "Riwayat tonton", "${com.ninonime.app.data.WatchHistory.entries.size} anime · di HP ini") { FavStore.tab = 1; openTab("favorit") }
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
        Section("Aplikasi")
        var cekUpd by remember { mutableStateOf(false) }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1)
                .clickable(enabled = !cekUpd) {
                    cekUpd = true
                    scope.launch {
                        val msg = com.ninonime.app.data.Updater.check(manual = true)
                        cekUpd = false
                        if (msg != null) Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                    }
                }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(NnIcons.get("refresh", 2f), null, tint = Nn.Gold, modifier = Modifier.size(20.dp))
            Text(if (cekUpd) "Memeriksa…" else "Periksa pembaruan", style = MaterialTheme.typography.titleSmall)
        }
        BackupSection()
        Section("Dukungan")
        TrakteerCard()
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1)) {
            KpRow("info", Nn.Gold, "Tentang aplikasi", "Versi ${BuildConfig.VERSION_NAME}") { AkunStore.page = "about" }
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
    if (askOut) AlertDialog(
        onDismissRequest = { askOut = false }, containerColor = Nn.S2,
        title = { Text("Keluar dari akun?", style = MaterialTheme.typography.titleMedium) },
        dismissButton = { TextButton({ askOut = false }) { Text("Batal", color = Nn.Mu) } },
        confirmButton = { TextButton({ askOut = false; scope.launch { AkunStore.page = null; com.ninonime.app.data.Push.unregister(); Account.signOut(); Toast.makeText(ctx, "Kamu sudah keluar", Toast.LENGTH_SHORT).show() } }) { Text("Keluar", color = Nn.RedT) } },
    )
}

@Composable
private fun Section(t: String) {
    Text(t.uppercase(), style = MaterialTheme.typography.labelSmall, color = Nn.Mu, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp), letterSpacing = 1.2.sp)
}


@Composable
private fun KpRow(icon: String, tint: Color, title: String, sub: String, danger: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(NnIcons.get(icon, 2f), null, tint = tint, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (danger) Nn.RedT else Nn.Tx)
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall)
        }
        if (!danger) Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun SqBtn(icon: String, tint: Color, onClick: () -> Unit) {
    Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(NnIcons.get(icon, 2f), null, tint = tint, modifier = Modifier.size(19.dp))
    }
}

/** Sakelar "Tampilkan Konten 18+": menyala → Folder 18+ di Beranda & 18+ di New Update; mati → semua jejak 18+ hilang. */
@Composable
internal fun MatureToggleRow() {
    val on = com.ninonime.app.data.MatureMode.show
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).clickable { com.ninonime.app.data.MatureMode.set(!on) }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(NnIcons.get("lock", 2f), null, tint = Nn.Gold, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text("Tampilkan Konten 18+", style = MaterialTheme.typography.titleSmall)
            Text("Folder 18+ di Beranda dan judul 18+ di New Update. Usia dikonfirmasi tiap kali aplikasi dibuka.", style = MaterialTheme.typography.bodySmall)
        }
        androidx.compose.material3.Switch(
            checked = on, onCheckedChange = { com.ninonime.app.data.MatureMode.set(it) },
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedTrackColor = Nn.Gold, checkedThumbColor = Nn.Bg, uncheckedTrackColor = Nn.S2, uncheckedThumbColor = Nn.Mu, uncheckedBorderColor = Nn.Line,
            ),
        )
    }
}
