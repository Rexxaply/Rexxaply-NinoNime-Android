package com.ninonime.desktop.ui.auth

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.platform.Browser
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Field
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.Toasts
import kotlinx.coroutines.launch
import java.net.URLEncoder

/** Nomor bot WhatsApp pembuat keypass, sama dengan WA_BOT di GateScreen.kt (HP). */
private const val WA_BOT = "6285190814446"

/** Akun yang belum punya keypass. Begitu 12 karakternya lengkap, langsung diperiksa. */
@Composable
fun KeypassScreen() {
    var code by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var opening by remember { mutableStateOf(false) }
    fun redeem(value: String) {
        if (busy) return
        busy = true; err = null
        Boot.scope.launch { err = attempt("Belum bisa memeriksa. Periksa koneksi internetmu.") { Account.redeem(value) }; busy = false }
    }
    fun ask() {
        if (opening) return
        opening = true
        Boot.scope.launch {
            attempt("Gagal membuka WhatsApp.") {
                val act = Account.requestActivation().first
                val text = "Kode aktivasi : ```$act```\n\n⚠️ Jangan hapus atau ubah pesan ini. Langsung kirim saja."
                check(Browser.open("https://wa.me/$WA_BOT?text=" + URLEncoder.encode(text, "UTF-8").replace("+", "%20")))
            }?.let { Toasts.show(it) }
            opening = false
        }
    }
    AuthFrame("Masukkan keypass", "Cukup sekali. Akun yang sudah punya keypass di HP langsung terbuka di sini.") {
        Field("Keypass", code, { v -> val (text, full) = AuthForm.keypass(v); if (text != code) { code = text; err = null; if (full) redeem(text) } },
            placeholder = "NK-XXXX-XXXX-XXXX", icon = "key", spacing = 1.5f, hint = if (busy) "Memeriksa…" else null, onSubmit = { if (AuthForm.keypass(code).second) redeem(code) })
        FormError(err)
        LinkText(if (opening) "Membuka WhatsApp…" else "Belum punya keypass? Minta lewat WhatsApp", icon = "wa", enabled = !opening, onClick = ::ask)
        Text("Kirim pesan yang sudah disiapkan ke bot, lalu tempel kode balasannya di kolom di atas.", fontSize = 13.sp, lineHeight = 19.sp, color = Nn.Mu)
        LinkText("Keluar dari akun ini", Modifier.align(Alignment.CenterHorizontally)) { Boot.scope.launch { Account.signOut() } }
    }
}
