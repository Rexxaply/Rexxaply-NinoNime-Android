package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.ProfileThemeMath as M
import com.ninonime.app.ui.screens.profile.ColorPicker
import com.ninonime.app.ui.screens.profile.ProfileSkin
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/** Tema profil (Edit Profil): Primary dan Accent dengan satu pemilih warna, atau otomatis mengikuti banner. Perubahan langsung diteruskan; pratinjau ada di kartu atas layar. */
@Composable
internal fun ThemePicker(primary: String, accent: String, now: ProfileSkin, video: String, image: String, onChange: (primary: String, accent: String) -> Unit) {
    var target by remember { mutableStateOf(0) }                          // 0 = primary, 1 = accent
    val cur = if (target == 0) primary else accent
    fun set(v: String) { if (target == 0) onChange(v, accent) else onChange(primary, v) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((i, label) in listOf("Primary", "Accent").withIndex()) {
                val v = if (i == 0) primary else accent
                val shown = M.parse(v)?.let { Color(0xFF000000.toInt() or it) } ?: if (i == 0) now.top else now.button
                val ink = Color(0xFF000000.toInt() or M.onColor(shown.toArgb() and 0xFFFFFF))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(14.dp)).background(shown)
                            .border(if (target == i) 2.5.dp else 1.dp, if (target == i) Nn.Tx else Nn.Line, RoundedCornerShape(14.dp)).clickable { target = i }.padding(10.dp),
                    ) {
                        Text(v.ifEmpty { "Auto" }, color = ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomStart))
                        Icon(NnIcons.get("pen", 2.2f), null, tint = ink, modifier = Modifier.align(Alignment.TopEnd).size(15.dp))
                    }
                    Text(label, color = if (target == i) Nn.Tx else Nn.Mu, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Text(if (primary.isEmpty() && accent.isEmpty()) "Warnanya mengikuti banner atau fotomu. Pilih warna di bawah kalau mau menentukan sendiri." else "Primary untuk bagian atas kartu, Accent untuk bagian bawah dan tombol.", color = Nn.Mu, fontSize = 12.sp, lineHeight = 17.sp)

        // pindah target = penunjuk dan ketikan mulai dari awal
        key(target) { ColorPicker(M.parse(cur) ?: ((if (target == 0) now.top else now.button).toArgb() and 0xFFFFFF), video, image) { set(M.hex(it)) } }
        val has = primary.isNotEmpty() || accent.isNotEmpty()
        Text(
            "Ikuti banner lagi", color = if (has) Color(0xFFFF6B70) else Nn.Mu, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, Nn.Line, RoundedCornerShape(16.dp))
                .clickable(enabled = has) { onChange("", "") }.padding(vertical = 13.dp),
        )
    }
}
