package com.ninonime.desktop.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.desktop.account.ProfileEdit
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.nav.SettingPage
import com.ninonime.desktop.platform.FilePick
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Field
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.MainButton
import com.ninonime.desktop.ui.common.SettingsPage
import com.ninonime.desktop.ui.common.Toasts
import kotlinx.coroutines.launch

@Composable
internal fun ProfilePage() = SettingsPage("Profil", "Yang dilihat orang lain di chat, komentar, dan papan peringkat.") {
    val nav = LocalNavigator.current
    var busy by remember { mutableStateOf(false) }
    fun run(done: String, work: suspend () -> Unit) {
        if (busy) return
        busy = true
        Boot.scope.launch { runCatching { work() }.onSuccess { Toasts.show(done) }.onFailure { Toasts.show(it.message ?: "Belum tersimpan. Coba lagi.") }; busy = false }
    }
    Row(Modifier.fillMaxWidth().background(Nn.S1, RoundedCornerShape(20.dp)).padding(18.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
        Avatar(84f)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Foto profil", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text("JPG, PNG, atau WebP, dipotong persegi dari tengah. GIF bergerak dipasang dari HP.", fontSize = 13.sp, lineHeight = 19.sp, color = Nn.Mu)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                LinkText(if (busy) "Menyimpan…" else "Ganti foto", icon = "image", enabled = !busy) { FilePick.open("Pilih foto profil", "jpg", "jpeg", "png", "webp")?.let { f -> run("Foto profil diganti") { ProfileEdit.photo(f) } } }
                if (!Account.profile?.avatar.isNullOrBlank()) LinkText("Hapus", icon = "trash", enabled = !busy) { run("Foto profil dihapus") { ProfileEdit.removePhoto() } }
                LinkText("Bingkai", icon = "sparkle") { nav.go(Route.Settings(SettingPage.LOOKS)) }
            }
        }
    }
    var name by remember(Account.nnName) { mutableStateOf(Account.nnName.orEmpty()) }
    EditCard(!busy && name.trim() != Account.nnName.orEmpty(), { run("Nama tampilan disimpan") { ProfileEdit.displayName(name.trim()) } }) {
        Field("Nama tampilan", name, { name = it.replace('\n', ' ').replace("@", "").take(24) }, placeholder = Account.username ?: "Nama tampilan", hint = "2 sampai 24 karakter, boleh huruf besar dan spasi. Kosongkan untuk memakai nama Ninokuu atau username.")
    }
    var user by remember(Account.username) { mutableStateOf(Account.username.orEmpty()) }
    EditCard(!busy && user != Account.username.orEmpty() && Account.USER_RE.matches(user), { run("Username diganti") { ProfileEdit.username(user) } }) {
        Field("Username", user, { user = Account.cleanUsername(it) }, placeholder = "username", hint = "3 sampai 20 karakter: huruf kecil, angka, titik, atau garis bawah, diawali huruf. Dipakai untuk masuk, dan hanya bisa diganti sekali tiap 7 hari.")
    }
}

/** Kotak isian dengan tombol simpan yang baru menyala setelah isinya berubah. */
@Composable
internal fun EditCard(ready: Boolean, onSave: () -> Unit, label: String = "Simpan", field: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().background(Nn.S1, RoundedCornerShape(20.dp)).padding(18.dp), Arrangement.spacedBy(14.dp)) {
    field()
    MainButton(label, enabled = ready, onClick = onSave)
}
