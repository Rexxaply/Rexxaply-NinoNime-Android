package com.ninonime.desktop.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Supa
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ask
import com.ninonime.desktop.ui.common.Field
import com.ninonime.desktop.ui.common.SettingGroup
import com.ninonime.desktop.ui.common.SettingRow
import com.ninonime.desktop.ui.common.SettingsPage
import com.ninonime.desktop.ui.common.Toasts
import kotlinx.coroutines.launch

@Composable
internal fun SecurityPage() {
    var ask by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { Account.identities() } }
    Box(Modifier.fillMaxSize()) {
        SettingsPage("Masuk dan keamanan") {
            SettingGroup("Akun") {
                SettingRow("mail", "Email", Supa.session?.email.orEmpty())
                val google = Account.identityList?.firstOrNull { it.provider == "google" }
                SettingRow("key", "Google", google?.let { "Terhubung" + it.email?.let { e -> " sebagai $e" }.orEmpty() } ?: "Belum terhubung. Menghubungkan Google dilakukan dari aplikasi HP.")
            }
            PasswordCard()
            KeypassCard { ask = true }
        }
        if (ask) Ask("Hapus keypass?", "Keypass ini dilepas dari akunmu dan tidak bisa dipakai lagi. NinoNime terkunci sampai kamu memasukkan keypass baru.", "Hapus", { ask = false }) {
            ask = false
            Boot.scope.launch { runCatching { Account.releaseKeypass() }.onSuccess { Toasts.show("Keypass dihapus") }.onFailure { Toasts.show(it.message ?: "Keypass belum terhapus. Coba lagi.") } }
        }
    }
}

@Composable
private fun PasswordCard() {
    var a by remember { mutableStateOf("") }; var b by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val wrong = when { a.isEmpty() -> null; a.length < 8 -> "Password minimal 8 karakter."; b.isNotEmpty() && a != b -> "Kedua password belum sama."; else -> null }
    EditCard(!busy && a.length >= 8 && a == b, {
        busy = true
        Boot.scope.launch { runCatching { Supa.updatePassword(a) }.onSuccess { a = ""; b = ""; Toasts.show("Password baru disimpan") }.onFailure { Toasts.show(it.message ?: "Password belum tersimpan. Coba lagi.") }; busy = false }
    }, "Simpan password") {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Field("Password baru", a, { a = it }, placeholder = "Minimal 8 karakter", password = true)
            Field("Ulangi password baru", b, { b = it }, password = true, hint = wrong ?: "Berlaku juga untuk aplikasi HP dan Ninokuu, karena akunnya satu.", hintColor = if (wrong != null) Nn.RedT else Nn.Mu)
        }
    }
}
