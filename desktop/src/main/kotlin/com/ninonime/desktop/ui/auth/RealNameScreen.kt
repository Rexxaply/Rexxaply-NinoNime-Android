package com.ninonime.desktop.ui.auth

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.ninonime.app.data.Account
import com.ninonime.app.data.RealName
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.ui.common.Field
import com.ninonime.desktop.ui.common.MainButton
import kotlinx.coroutines.launch

@Composable
fun RealNameScreen() {
    var name by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun save() {
        if (busy) return
        err = RealName.error(name)
        if (err != null) return
        busy = true
        Boot.scope.launch { err = attempt("Gagal menyimpan. Periksa koneksi internetmu.") { Account.saveRealName(name) }; busy = false }
    }
    AuthFrame("Isi nama asli", "Nama ini hanya tersimpan di database dan tidak tampil ke pengguna lain. Bisa diubah lagi sehari setelah disimpan.") {
        Field("Nama asli", name, { name = it.take(RealName.MAX + 10); err = null }, icon = "user", onSubmit = ::save)
        FormError(err)
        MainButton("Simpan dan buka NinoNime", Modifier.fillMaxWidth(), busy = busy, onClick = ::save)
    }
}
