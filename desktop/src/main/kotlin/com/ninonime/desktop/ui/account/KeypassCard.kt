package com.ninonime.desktop.ui.account

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.ninonime.app.data.Account
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.SettingGroup
import com.ninonime.desktop.ui.common.SettingRow
import com.ninonime.desktop.ui.common.Toasts

/** Keypass disamarkan sampai diminta tampil. */
@Composable
internal fun KeypassCard(onRemove: () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    val clip = LocalClipboardManager.current
    val code = Account.keypass
    if (code.isEmpty()) return
    SettingGroup("Keypass") {
        SettingRow("key", if (shown) code else code.mapIndexed { i, c -> if (c == '-' || i >= code.length - 4) c else '•' }.joinToString(""), "Terikat ke akunmu. Jangan dibagikan.") {
            Row {
                IconBtn(if (shown) "eyeOff" else "eye", if (shown) "Sembunyikan keypass" else "Tampilkan keypass", tint = Nn.Mu) { shown = !shown }
                IconBtn("copy", "Salin keypass", tint = Nn.Mu) { clip.setText(AnnotatedString(code)); Toasts.show("Keypass disalin") }
            }
        }
        SettingRow("trash", "Hapus keypass", "Lepas keypass dari akun ini", tint = Nn.RedT, onClick = onRemove) {}
    }
}
