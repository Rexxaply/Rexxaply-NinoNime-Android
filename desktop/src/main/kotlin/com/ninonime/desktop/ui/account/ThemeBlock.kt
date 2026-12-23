package com.ninonime.desktop.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.ProfileThemeMath
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.profile.rememberSkin

/** Warna profil: Primary dan Accent dengan satu pemilih warna, atau otomatis mengikuti [banner] lalu [avatar]. null = auto. */
@Composable
internal fun ThemeBlock(primary: String?, accent: String?, banner: String, avatar: String, onChange: (String?, String?) -> Unit) {
    var second by remember { mutableStateOf(false) }
    val k = rememberSkin(primary, accent, banner, avatar)
    val a = ProfileThemeMath.parse(primary) ?: (k.top.toArgb() and 0xFFFFFF)
    val b = ProfileThemeMath.parse(accent) ?: (k.button.toArgb() and 0xFFFFFF)
    val auto = primary == null && accent == null
    Text(if (auto) "Warnanya mengikuti banner atau fotomu. Pilih warna di bawah kalau mau menentukan sendiri." else "Primary untuk bagian atas kartu, Accent untuk bagian bawah dan tombol.", fontSize = 13.sp, lineHeight = 19.sp, color = Nn.Mu)
    Row(Modifier.widthIn(max = 520.dp).fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Swatch("Primary", primary ?: "Auto", a, !second) { second = false }
        Swatch("Accent", accent ?: "Auto", b, second) { second = true }
    }
    // pindah target = penunjuk dan ketikan mulai dari awal
    key(second) { ColorPicker(if (second) b else a, banner.ifEmpty { avatar }) { c -> ProfileThemeMath.hex(c).let { if (second) onChange(primary, it) else onChange(it, accent) } } }
    LinkText("Ikuti banner lagi", icon = "refresh", enabled = !auto) { onChange(null, null) }
}

@Composable
private fun RowScope.Swatch(label: String, value: String, rgb: Int, on: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }; val shape = RoundedCornerShape(16.dp); val ink = solid(ProfileThemeMath.onColor(rgb))
    Box(Modifier.weight(1f).height(64.dp).semantics { selected = on }.press(src, shape, onClick = onClick).background(solid(rgb), shape).border(if (on) 2.5.dp else 1.dp, if (on) Color.White else Nn.Line, shape).padding(horizontal = 13.dp, vertical = 9.dp)) {
        Text(label, Modifier.align(Alignment.TopStart), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ink)
        Text(value, Modifier.align(Alignment.BottomStart), fontSize = 12.5.sp, color = ink)
    }
}
