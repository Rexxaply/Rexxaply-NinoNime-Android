package com.ninonime.desktop.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Account
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.ui.common.Field
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.MainButton
import kotlinx.coroutines.launch

/** Masuk dengan username atau email. Judulnya ikut di sini hanya di tampilan dua kolom; di jendela sempit judulnya milik kartu. */
@Composable
fun LoginForm(name: String, onName: (String) -> Unit, onRegister: () -> Unit, onForgot: () -> Unit) {
    var pw by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun submit() {
        if (busy) return
        err = when { name.isBlank() -> "Isi username atau email."; pw.isEmpty() -> "Isi password."; else -> null }
        if (err != null) return
        busy = true
        Boot.scope.launch { err = attempt("Gagal masuk. Periksa koneksi internetmu.") { Account.signIn(name, pw) }; busy = false }
    }
    val fields: @Composable ColumnScope.() -> Unit = {
        Field("Username atau email", name, { onName(it); err = null }, placeholder = "username atau nama@email.com", icon = "user", onSubmit = ::submit)
        Field("Password", pw, { pw = it; err = null }, placeholder = "Minimal 8 karakter", icon = "lock", password = true, onSubmit = ::submit)
        FormError(err)
        MainButton(if (busy) "Memeriksa" else "Masuk", Modifier.fillMaxWidth(), busy = busy, onClick = ::submit)
        GhostButton("Daftar akun baru", Modifier.fillMaxWidth(), enabled = !busy, onClick = onRegister)
        LinkText("Lupa password?", Modifier.align(Alignment.CenterHorizontally), onClick = onForgot)
    }
    if (LocalAuthLayout.current.wide) AuthColumn("Masuk ke NinoNime", "Pakai akun yang sama dengan aplikasi HP.", Modifier.fillMaxWidth(), fields)
    else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp), content = fields)
}
