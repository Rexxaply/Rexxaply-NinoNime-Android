package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.ProfileThemeMath as M
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.theme.Nn

/** Tema profil yang sudah dihitung: permukaan kartu (selalu terbaca), garis & tombol beraksen. null = tampilan bawaan. */
internal class ProfileTheme(val surfaceA: Color, val surfaceB: Color, val accent: Color, val onAccent: Color) {
    val brush: Brush get() = Brush.linearGradient(listOf(surfaceA, surfaceB))
    companion object {
        fun of(primary: String?, accent: String?): ProfileTheme? {
            val p = M.parse(primary); val a = M.parse(accent)
            if (p == null && a == null) return null
            val pc = p ?: 0x7E1D22; val ac = M.visibleOnDark(a ?: 0xF2B33D)
            return ProfileTheme(Color(0xFF000000.toInt() or M.surface(pc, .70)), Color(0xFF000000.toInt() or M.surface(M.mix(pc, ac, .45), .55)), Color(0xFF000000.toInt() or ac), Color(0xFF000000.toInt() or M.onColor(ac)))
        }
    }
}

private val PRESETS = listOf("#E0242B", "#F2B33D", "#FF8A3D", "#34D399", "#06B6D4", "#38BDF8", "#6366F1", "#A78BFA", "#EC4899", "#94A3B8")

/** Pilih warna lewat tiga penggeser H/S/V (tanpa pustaka tambahan) → #RRGGBB. */
private fun hsv(rgb: Int): FloatArray = FloatArray(3).also { android.graphics.Color.RGBToHSV((rgb shr 16) and 255, (rgb shr 8) and 255, rgb and 255, it) }
private fun fromHsv(h: Float, s: Float, v: Float): Int = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)) and 0xFFFFFF

/** Pemilih tema profil (dipakai di Edit Profil): preset, hex, penggeser, Reset ke Default. Perubahan langsung diteruskan; pratinjau ada di kartu atas layar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ThemePicker(primary: String, accent: String, onChange: (primary: String, accent: String) -> Unit) {
    var target by remember { mutableStateOf(0) }                          // 0 = primary, 1 = accent
    val cur = if (target == 0) primary else accent
    fun set(v: String) { if (target == 0) onChange(v, accent) else onChange(primary, v) }
    val curValid = cur.isEmpty() || M.isHex(cur)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((i, t) in listOf("Primary", "Accent").withIndex()) {
                val v = if (i == 0) primary else accent
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (target == i) Nn.S2 else Nn.Bg)
                        .border(1.dp, if (target == i) Nn.Gold else Nn.Line, RoundedCornerShape(14.dp)).clickable { target = i }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(Modifier.size(22.dp).clip(CircleShape).background(M.parse(v)?.let { Color(0xFF000000.toInt() or it) } ?: Nn.S2).border(1.dp, Nn.Line, CircleShape))
                    Column { Text(t, color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.Bold); Text(v.ifEmpty { "Bawaan" }, color = Nn.Mu, fontSize = 11.sp) }
                }
            }
        }
        Text(if (target == 0) "Primary: latar kartu profil (gradasi)." else "Accent: garis tepi, tombol, dan sorotan.", color = Nn.Mu, fontSize = 11.sp)

        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (hx in PRESETS) {
                val on = cur.equals(hx, true)
                Box(Modifier.size(34.dp).clip(CircleShape).background(Color(0xFF000000.toInt() or M.parse(hx)!!))
                    .border(if (on) 3.dp else 1.dp, if (on) Nn.Tx else Nn.Line, CircleShape).clickable { set(hx) })
            }
        }
        NnField("Kode warna (#RRGGBB)", cur, { v ->
            val t = v.trim().uppercase().filter { it == '#' || it in '0'..'9' || it in 'A'..'F' }.take(7)
            set(if (t.isEmpty() || t.startsWith("#")) t else "#$t")
        }, placeholder = "#RRGGBB", hint = if (curValid) null else "Format harus #RRGGBB (6 digit hex).", hintColor = Color(0xFFFF6B70))

        val base = M.parse(cur) ?: M.parse(if (target == 0) "#7E1D22" else "#F2B33D")!!
        val hv = hsv(base)
        val tr = SliderDefaults.colors(thumbColor = Nn.Gold, activeTrackColor = Nn.Gold, inactiveTrackColor = Nn.S2)
        for ((label, idx, max) in listOf(Triple("Warna", 0, 360f), Triple("Pekat", 1, 1f), Triple("Terang", 2, 1f))) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(label, color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.width(48.dp))
                Slider(hv[idx], { x ->
                    val n = hv.copyOf(); n[idx] = x
                    set(M.hex(fromHsv(n[0], n[1], n[2])))
                }, valueRange = 0f..max, colors = tr, modifier = Modifier.weight(1f))
            }
        }
        val has = primary.isNotEmpty() || accent.isNotEmpty()
        Text(
            "Reset ke Default", color = if (has) Color(0xFFFF6B70) else Nn.Mu, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, Nn.Line, RoundedCornerShape(16.dp))
                .clickable(enabled = has) { onChange("", "") }.padding(vertical = 13.dp),
        )
    }
}
