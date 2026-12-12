package com.ninonime.app.ui.screens

import com.ninonime.app.ui.common.NnAlert
import com.ninonime.app.ui.common.NnTextButton

import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.style.TextDecoration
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Admin
import com.ninonime.app.data.BotKeyRow
import com.ninonime.app.data.KeypassRow
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

private class Confirm(val title: String, val msg: String, val ok: String, val action: suspend () -> Unit)

/** Panel developer (khusus admin): buat & kelola keypass, kunci bot WhatsApp. Sama dengan js/admin.js versi web. */
@Composable
fun AdminScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    var rows by remember { mutableStateOf<List<KeypassRow>?>(null) }
    var listErr by remember { mutableStateOf<String?>(null) }
    var bots by remember { mutableStateOf<List<BotKeyRow>>(emptyList()) }
    var note by rememberSaveable { mutableStateOf("") }
    var count by rememberSaveable { mutableStateOf("1") }
    var making by remember { mutableStateOf(false) }
    var newCodes by remember { mutableStateOf<List<String>>(emptyList()) }
    var botLabel by rememberSaveable { mutableStateOf("") }
    var makingBot by remember { mutableStateOf(false) }
    var newBot by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    var tab by rememberSaveable { mutableStateOf(0) }

    fun toast(s: String) = com.ninonime.app.ui.common.NnToast.show(s)
    fun copy(s: String, msg: String) { clip.setText(AnnotatedString(s)); toast(msg) }
    suspend fun loadList() { try { rows = Admin.keypasses(); listErr = null } catch (e: Exception) { listErr = e.message ?: "Gagal memuat daftar." } }
    suspend fun loadBots() { runCatching { bots = Admin.botKeys() } }
    LaunchedEffect(Unit) { loadList(); loadBots() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
        Row(Modifier.padding(top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconBtn("back", Nn.Tx, onBack)
            Text("Panel developer", style = MaterialTheme.typography.titleLarge)
        }

        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Ringkasan", "Pengumuman", "Moderasi", "Pendukung", "Keypass", "Domain", "Kesehatan", "Ninokuu", "Database").forEachIndexed { i, l ->
                Text(l, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (tab == i) Nn.Gold else Nn.Mu,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (tab == i) Nn.Gold.copy(alpha = .16f) else Nn.S1).clickable { tab = i }.padding(horizontal = 11.dp, vertical = 9.dp))
            }
        }
        when (tab) { 0 -> DevOverview(); 1 -> DevAnnounce(); 2 -> DevModerate(); 3 -> { DevSupport(); DevMature() }; 5 -> DevConfig(); 6 -> DevHealth(); 7 -> DevNinokuu(); 8 -> DevDatabase() }
        if (tab == 4) Column {
        // ---- buat keypass ----
        Card {
            Text("Buat keypass baru", style = MaterialTheme.typography.titleSmall)
            Text("Satu keypass untuk satu akun. Kirim ke pengguna lewat WhatsApp; setelah dipakai, keypass terikat ke akun itu.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NnField("", note, { note = it.take(80) }, Modifier.weight(1f), placeholder = "Catatan (mis. nama pembeli)")
                NnField("", count, { count = it.filter(Char::isDigit).take(2) }, Modifier.width(76.dp), placeholder = "1",
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
            NnButton("Buat keypass", {
                scope.launch {
                    making = true
                    try { newCodes = Admin.makeKeypass(count.toIntOrNull() ?: 1, note); loadList() } catch (e: Exception) { toast(e.message ?: "Gagal membuat keypass.") }
                    making = false
                }
            }, busy = making, icon = "key")
            if (newCodes.isNotEmpty()) NewBox {
                newCodes.forEach { Text(it, fontFamily = FontFamily.Monospace, color = Nn.Gold, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                NnButton("Salin semua", { copy(newCodes.joinToString("\n"), "Keypass disalin") }, primary = false, icon = "copy")
            }
        }

        // ---- kunci bot ----
        Spacer(Modifier.height(14.dp))
        Card {
            Text("Kunci bot WhatsApp", style = MaterialTheme.typography.titleSmall)
            Text("Bot memakai kunci ini untuk membuat keypass otomatis dari pesan berisi kode aktivasi + email. Kunci hanya tampil sekali; simpan di pengaturan bot.", style = MaterialTheme.typography.bodySmall)
            NnField("", botLabel, { botLabel = it.take(60) }, placeholder = "Nama bot (mis. Bot Termux)")
            NnButton("Buat kunci", {
                scope.launch {
                    makingBot = true
                    try { newBot = Admin.makeBotKey(botLabel); loadBots() } catch (e: Exception) { toast(e.message ?: "Gagal membuat kunci bot.") }
                    makingBot = false
                }
            }, primary = false, busy = makingBot)
            newBot?.let { k ->
                NewBox {
                    Text(k, fontFamily = FontFamily.Monospace, color = Nn.Gold, fontSize = 13.sp)
                    Text("Salin sekarang. Kunci ini tidak bisa dilihat lagi.", style = MaterialTheme.typography.bodySmall)
                    NnButton("Salin kunci bot", { copy(k, "Kunci bot disalin") }, primary = false, icon = "copy")
                }
            }
            bots.forEach { b ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nn.S2).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(b.label ?: "Bot", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Dibuat ${Admin.fmtDate(b.createdAt)}" + (if (b.lastUsedAt != null) " · terakhir dipakai ${Admin.fmtDate(b.lastUsedAt)}" else " · belum dipakai") + (if (b.revoked) " · DICABUT" else ""),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (!b.revoked) IconBtn("ban", Nn.Mu) {
                        confirm = Confirm("Cabut kunci bot?", "Bot dengan kunci ini tidak bisa lagi membuat keypass.", "Cabut") { Admin.revokeBotKey(b.id); loadBots(); toast("Kunci bot dicabut") }
                    }
                }
            }
        }

        // ---- daftar keypass ----
        Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Daftar keypass", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            IconBtn("refresh", Nn.Mu) { scope.launch { loadList(); loadBots() } }
        }
        val list = rows
        val unused = list?.count { it.redeemedAt == null } ?: 0
        if (unused > 0) {
            NnButton("Hapus semua yang tidak dipakai ($unused)", {
                confirm = Confirm("Bersihkan keypass", "Semua keypass yang belum pernah dipakai (termasuk yang sudah kedaluwarsa) akan dihapus. Keypass yang sedang dipakai tidak tersentuh.", "Hapus") {
                    val n = Admin.deleteUnused(); loadList(); toast("$n keypass dihapus")
                }
            }, primary = false, icon = "trash")
            Spacer(Modifier.height(10.dp))
        }
        when {
            listErr != null -> Text(listErr!!, color = Nn.RedT, style = MaterialTheme.typography.bodySmall)
            list == null -> Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp)) }
            list.isEmpty() -> Text("Belum ada keypass", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().padding(20.dp))
            else -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1)) {
                list.forEachIndexed { i, r ->
                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
                    KeypassItem(
                        r, onCopy = { copy(r.code, "Disalin") },
                        onRevoke = {
                            scope.launch {
                                try { Admin.revoke(r.code, !r.revoked); toast(if (!r.revoked) "Keypass dicabut" else "Keypass dipulihkan"); loadList() } catch (e: Exception) { toast(e.message ?: "Gagal.") }
                            }
                        },
                        onDelete = {
                            confirm = Confirm("Hapus keypass", "Hapus ${r.code}? Keypass ini hilang dari daftar dan tidak bisa dipakai.", "Hapus") { Admin.delete(r.code); loadList(); toast("Keypass dihapus") }
                        },
                    )
                }
            }
        }
        }
        Spacer(Modifier.height(130.dp))
    }

    confirm?.let { c ->
        NnAlert(
        danger = true,
            onDismissRequest = { confirm = null }, containerColor = Nn.S2,
            title = { Text(c.title, style = MaterialTheme.typography.titleMedium) },
            text = { Text(c.msg, style = MaterialTheme.typography.bodyMedium) },
            dismissButton = { NnTextButton({ confirm = null }) { Text("Batal") } },
            confirmButton = {
                NnTextButton({
                    confirm = null
                    scope.launch { try { c.action() } catch (e: Exception) { toast(e.message ?: "Gagal.") } }
                }) { Text(c.ok) }
            },
        )
    }
}

@Composable
private fun KeypassItem(r: KeypassRow, onCopy: () -> Unit, onRevoke: () -> Unit, onDelete: () -> Unit) {
    val (kind, label) = r.status
    val tone = when (kind) { "on" -> Nn.Ok; "new" -> Nn.Gold; "exp" -> Nn.RedT; else -> Nn.Mu }
    val who = when {
        r.redeemedAt != null -> r.email ?: "akun terhapus"
        r.reservedEmail != null -> "Untuk ${r.reservedEmail}"
        else -> "Belum ada pemilik"
    }
    val meta = buildString {
        append(who)
        if (!r.wa.isNullOrEmpty()) append(" · WA ").append(r.wa)
        val n = r.note
        if (!n.isNullOrEmpty()) append(if (n.startsWith("bot:")) " · dari bot" else " · $n")
        append(" · ").append(Admin.fmtDate(r.createdAt))
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(r.code, fontFamily = FontFamily.Monospace, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.9.sp, color = if (r.revoked) Nn.Mu else Nn.Gold, textDecoration = if (r.revoked) TextDecoration.LineThrough else null)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
                Text(
                    label, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = tone, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(99.dp)).background((if (kind == "off") Color.White.copy(alpha = .08f) else tone.copy(alpha = .14f))).padding(horizontal = 8.dp, vertical = 1.dp),
                )
                Text(meta, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            }
        }
        IconBtn("copy", Nn.Mu, onCopy)
        if (r.inUse || r.revoked) IconBtn(if (r.revoked) "restore" else "ban", Nn.Mu, onRevoke)
        if (!r.inUse) IconBtn("trash", Nn.RedT, onDelete)
    }
}

@Composable
private fun Card(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Nn.S1).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

@Composable
private fun NewBox(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nn.Bg)
            .drawBehind { drawRoundRect(Nn.Gold.copy(alpha = .4f), cornerRadius = CornerRadius(14.dp.toPx()), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))) }
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp), content = content,
    )
}

@Composable
private fun IconBtn(name: String, tint: Color, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(NnIcons.get(name, 2f), contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}
