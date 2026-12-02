package com.ninonime.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

/** Keypass NinoNime di dalam halaman Akun: lihat/salin/hapus, atau masukkan bila belum ada. */
@Composable
internal fun KeypassSection(onKeypass: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    var showKp by remember { mutableStateOf(false) }
    var askDel by remember { mutableStateOf(false) }
    val kp = Account.keypass
    val hasKp = Account.access == true && kp.isNotEmpty()

    Text("KEYPASS", style = MaterialTheme.typography.labelSmall, color = Nn.Mu, letterSpacing = 1.2.sp, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1)) {
        if (!hasKp) {
            KpLine("key", Nn.Gold, "Keypass NinoNime", "Belum ada · ketuk untuk memasukkan keypass", chev = true, onClick = onKeypass)
        } else {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(NnIcons.get("key", 2f), null, tint = Nn.Gold, modifier = Modifier.size(20.dp))
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text("Keypass NinoNime", style = MaterialTheme.typography.titleSmall)
                    Text(if (showKp) kp else "•".repeat(14), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                }
                IconTap(if (showKp) "eyeOff" else "eye", if (showKp) Nn.Gold else Nn.Mu) { showKp = !showKp }
                IconTap("copy", Nn.Mu) { clip.setText(AnnotatedString(kp)); Toast.makeText(ctx, "Keypass disalin", Toast.LENGTH_SHORT).show() }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
            KpLine("trash", Nn.RedT, "Hapus keypass", "Lepas keypass dari akun ini", chev = false, danger = true) { askDel = true }
        }
    }
    if (hasKp) Text("Keypass ini terikat ke akunmu. Jangan dibagikan.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 6.dp, top = 8.dp))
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
}

@Composable
private fun KpLine(icon: String, tint: Color, title: String, sub: String, chev: Boolean, danger: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(NnIcons.get(icon, 2f), null, tint = tint, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (danger) Nn.RedT else Nn.Tx)
            Text(sub, style = MaterialTheme.typography.bodySmall)
        }
        if (chev) Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun IconTap(icon: String, tint: Color, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(NnIcons.get(icon, 2f), null, tint = tint, modifier = Modifier.size(20.dp))
    }
}
