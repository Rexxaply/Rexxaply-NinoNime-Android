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
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var askOut by remember { mutableStateOf(false) }
    var showKp by remember { mutableStateOf(false) }
    var askDel by remember { mutableStateOf(false) }
    val clip = LocalClipboardManager.current

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
        Text("Akun", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 22.dp, bottom = 18.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Nn.S1).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(Nn.S2), contentAlignment = Alignment.Center) {
                Text(Account.displayName.take(1).uppercase(), color = Nn.Gold, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            }
            Column(Modifier.weight(1f)) {
                Text(Account.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text(listOfNotNull(Account.username?.let { "@$it" }, Supa.session?.email).joinToString(" · "), style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
        }
        LevelCard()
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
        Section("Keypass")
        val kp = Account.keypass
        val hasKp = Account.access == true && kp.isNotEmpty()
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1)) {
            if (!hasKp) {
                // belum punya keypass: satu baris saja; ketuk → gerbang keypass (di sana ada juga tombol minta ke bot WhatsApp)
                KpRow("key", Nn.Gold, "Keypass NinoNime", "Belum ada · ketuk untuk memasukkan keypass", onClick = onKeypass)
            } else {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(NnIcons.get("key", 2f), null, tint = Nn.Gold, modifier = Modifier.size(20.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Keypass NinoNime", style = MaterialTheme.typography.titleSmall)
                        Text(if (showKp) kp else "•".repeat(14), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    }
                    SqBtn(if (showKp) "eyeOff" else "eye", if (showKp) Nn.Gold else Nn.Mu) { showKp = !showKp }
                    SqBtn("copy", Nn.Mu) { clip.setText(AnnotatedString(kp)); Toast.makeText(ctx, "Keypass disalin", Toast.LENGTH_SHORT).show() }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
                KpRow("trash", Nn.RedT, "Hapus keypass", "Lepas keypass dari akun ini", danger = true) { askDel = true }
            }
        }
        if (hasKp) Text("Keypass ini terikat ke akunmu. Jangan dibagikan.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 6.dp, top = 8.dp))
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
        BackupSection()
        Section("Sesi")
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).clickable { askOut = true }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(NnIcons.get("out", 2f), null, tint = Nn.RedT, modifier = Modifier.size(20.dp))
            Text("Keluar", style = MaterialTheme.typography.titleSmall, color = Nn.RedT)
        }
        var cekUpd by remember { mutableStateOf(false) }
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(18.dp)).background(Nn.S1)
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
        Text("NinoNime versi ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().padding(top = 22.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(130.dp))
    }
    if (askDel) AlertDialog(
        onDismissRequest = { askDel = false }, containerColor = Nn.S2,
        title = { Text("Hapus keypass?", style = MaterialTheme.typography.titleMedium) },
        text = { Text("Keypass ini akan dihapus dari akunmu dan tidak bisa dipakai lagi. NinoNime akan terkunci sampai kamu memasukkan keypass baru (bisa diminta lagi lewat bot WhatsApp).", style = MaterialTheme.typography.bodyMedium) },
        dismissButton = { TextButton({ askDel = false }) { Text("Batal", color = Nn.Mu) } },
        confirmButton = {
            TextButton({
                askDel = false
                scope.launch {
                    try { Account.releaseKeypass(); Toast.makeText(ctx, "Keypass dihapus", Toast.LENGTH_SHORT).show() }
                    catch (e: Exception) { Toast.makeText(ctx, e.message ?: "Gagal menghapus keypass.", Toast.LENGTH_SHORT).show() }
                }
            }) { Text("Hapus", color = Nn.RedT) }
        },
    )
    if (askOut) AlertDialog(
        onDismissRequest = { askOut = false }, containerColor = Nn.S2,
        title = { Text("Keluar dari akun?", style = MaterialTheme.typography.titleMedium) },
        dismissButton = { TextButton({ askOut = false }) { Text("Batal", color = Nn.Mu) } },
        confirmButton = { TextButton({ askOut = false; scope.launch { Account.signOut(); Toast.makeText(ctx, "Kamu sudah keluar", Toast.LENGTH_SHORT).show() } }) { Text("Keluar", color = Nn.RedT) } },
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
            Text(sub, style = MaterialTheme.typography.bodySmall)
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
