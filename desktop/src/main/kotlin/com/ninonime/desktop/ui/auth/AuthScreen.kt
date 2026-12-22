package com.ninonime.desktop.ui.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.ninonime.desktop.ui.auth.scan.ScanPanel

private enum class Face { LOGIN, REGISTER, FORGOT }

/** Masuk, Daftar, atau Lupa password; masing-masing di berkasnya sendiri. */
@Composable
fun AuthScreen() {
    var face by rememberSaveable { mutableStateOf(Face.LOGIN) }
    var name by rememberSaveable { mutableStateOf("") }
    when (face) {
        Face.LOGIN -> LoginScreen(form = { LoginForm(name, { name = it }, onRegister = { face = Face.REGISTER }, onForgot = { face = Face.FORGOT }) }, scan = { ScanPanel() })
        Face.REGISTER -> RegisterForm(onLogin = { email -> if (email != null) name = email; face = Face.LOGIN })
        Face.FORGOT -> ForgotForm(name, onBack = { face = Face.LOGIN })
    }
}
