package com.ninonime.desktop.ui.auth

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.ninonime.app.data.Account
import com.ninonime.app.data.Supa
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Field
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.MainButton
import com.ninonime.desktop.ui.common.Toasts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** [onLogin] menerima email bila akun baru perlu konfirmasi email dulu. */
@Composable
fun RegisterForm(onLogin: (String?) -> Unit) {
    var user by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var agree by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf<Pair<String, Color>?>(null) }
    var free by remember { mutableStateOf<Boolean?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    // username diperiksa ke server setelah berhenti mengetik
    LaunchedEffect(user) {
        free = null
        if (user.isEmpty()) { hint = null; return@LaunchedEffect }
        if (!Account.USER_RE.matches(user)) { free = false; hint = "3–20 karakter, diawali huruf." to Nn.RedT; return@LaunchedEffect }
        hint = "Memeriksa…" to Nn.Mu
        delay(450)
        try {
            val (ok, why) = Account.usernameFree(user)
            free = ok; hint = if (ok) "Username tersedia" to Nn.Ok else (why ?: "Username sudah dipakai") to Nn.RedT
        } catch (e: CancellationException) { throw e } catch (e: Exception) { hint = "Belum bisa diperiksa. Dicek lagi saat mendaftar." to Nn.Mu }
    }
    fun submit() {
        if (busy) return
        val mail = email.trim()
        err = when {
            !Account.USER_RE.matches(user) || free == false -> "Pilih username lain."
            !AuthForm.validEmail(mail) -> AuthForm.EMAIL_HINT
            pw.length < 8 -> "Password minimal 8 karakter."
            !agree -> "Centang persetujuan Ketentuan & Privasi dulu."
            else -> null
        }
        if (err != null) return
        busy = true
        Boot.scope.launch {
            err = attempt("Gagal mendaftar. Periksa koneksi internetmu.") {
                Account.reserveUsername(user, mail)
                if (Supa.signUp(mail, pw, user)) { Toasts.show("Email konfirmasi dikirim ke $mail. Buka tautannya, lalu masuk di sini."); onLogin(mail) } else Account.afterSignIn()
            }
            busy = false
        }
    }
    AuthFrame("Daftar akun NinoNime", "Satu akun untuk HP dan PC.") {
        Field("Username", user, { user = Account.cleanUsername(it); err = null }, placeholder = "contoh: nino_fan", icon = "user", hint = hint?.first, hintColor = hint?.second ?: Nn.Mu, onSubmit = ::submit)
        Field("Email", email, { email = it; err = null }, placeholder = "nama@email.com", icon = "mail", onSubmit = ::submit)
        Field("Password", pw, { pw = it; err = null }, placeholder = "Minimal 8 karakter", icon = "lock", password = true, onSubmit = ::submit)
        TermsCheck(agree) { agree = it; err = null }
        FormError(err)
        MainButton("Daftar", Modifier.fillMaxWidth(), busy = busy, onClick = ::submit)
        GhostButton("Sudah punya akun? Masuk", Modifier.fillMaxWidth(), enabled = !busy) { onLogin(null) }
    }
}
