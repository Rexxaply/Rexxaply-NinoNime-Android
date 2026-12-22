package com.ninonime.desktop.ui.auth

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.ninonime.app.data.Supa
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Field
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.MainButton
import kotlinx.coroutines.launch

@Composable
fun ForgotForm(name: String, onBack: () -> Unit) {
    var email by remember { mutableStateOf(if ('@' in name) name else "") }
    var err by remember { mutableStateOf<String?>(null) }
    var sent by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun send() {
        if (busy) return
        if (!AuthForm.validEmail(email.trim())) { err = AuthForm.EMAIL_HINT; return }
        busy = true; err = null; sent = false
        Boot.scope.launch { err = attempt("Gagal mengirim. Coba lagi.") { Supa.recover(email) }; sent = err == null; busy = false }
    }
    AuthFrame("Lupa password?", "Kami kirim tautan untuk membuat password baru.") {
        Field("Email", email, { email = it; err = null; sent = false }, placeholder = "nama@email.com", icon = "mail",
            hint = if (sent) "Jika email itu terdaftar, tautan reset sudah dikirim. Cek kotak masuk dan folder spam." else null, hintColor = Nn.Ok, onSubmit = ::send)
        FormError(err)
        MainButton("Kirim tautan reset", Modifier.fillMaxWidth(), busy = busy, onClick = ::send)
        GhostButton("Kembali ke Masuk", Modifier.fillMaxWidth(), onClick = onBack)
    }
}
