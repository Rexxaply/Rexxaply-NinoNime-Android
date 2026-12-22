package com.ninonime.desktop.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.press

private val TERMS = listOf(
    "NinoNime hanya untuk pengguna yang diundang pemiliknya.",
    "Keypass bersifat pribadi: jangan dibagikan atau dijual. Pemilik dapat mencabutnya bila ada penyalahgunaan.",
    "Email, username, favorit, dan riwayat tontonanmu disimpan di server supaya sama di semua perangkatmu.",
    "Password disimpan terenkripsi, bukan teks asli.",
)

/** Kotak persetujuan; isinya dibuka di tempat yang sama tanpa jendela baru. */
@Composable
fun TermsCheck(checked: Boolean, onChange: (Boolean) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val src = remember { MutableInteractionSource() }
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).semantics { toggleableState = ToggleableState(checked) }.press(src, RoundedCornerShape(12.dp), role = Role.Checkbox) { onChange(!checked) }.padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            val shape = RoundedCornerShape(7.dp)
            Box(Modifier.size(22.dp).background(if (checked) Nn.Red else Color.Transparent, shape).border(1.5.dp, if (checked) Nn.Red else Nn.Mu, shape), contentAlignment = Alignment.Center) {
                if (checked) Ic("check", size = 14.dp, tint = Color.White)
            }
            Text("Saya menyetujui Ketentuan & Privasi", fontSize = 14.sp)
        }
        LinkText(if (open) "Tutup ketentuan" else "Baca ketentuan") { open = !open }
        AnimatedVisibility(open) {
            Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { TERMS.forEach { Text(it, fontSize = 13.sp, lineHeight = 19.sp, color = Nn.Soft) } }
        }
    }
}
