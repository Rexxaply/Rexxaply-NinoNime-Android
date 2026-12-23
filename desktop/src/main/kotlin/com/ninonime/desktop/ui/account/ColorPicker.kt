package com.ninonime.desktop.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.ninonime.app.data.ColorPick
import com.ninonime.app.ui.common.ColorField
import com.ninonime.app.ui.common.ColorSampler
import com.ninonime.app.ui.common.HueBar
import com.ninonime.app.ui.common.PipetteIcon
import com.ninonime.desktop.theme.Jakarta
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.common.rememberImage

private val PRESETS = intArrayOf(0xE0242B, 0xF2B33D, 0xFF8A3D, 0x34D399, 0x06B6D4, 0x38BDF8, 0x6366F1, 0xA78BFA, 0xEC4899, 0x94A3B8)
private val Pill = RoundedCornerShape(20.dp)
internal fun solid(rgb: Int) = Color(0xFF000000.toInt() or rgb)

/**
 * Pemilih warna, sama dengan di HP: bidang warna, bilah rona, ambil warna dari gambar, kode yang bisa diketik dan disalin (HEX, RGB, HSL), dan warna siap pakai.
 * [color] = warna yang sedang dipakai (0xRRGGBB). [image] = banner atau foto untuk alat ambil warna; kosong = alatnya tidak tampil.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColorPicker(color: Int, image: String, onPick: (Int) -> Unit) {
    var kept by remember { mutableStateOf(ColorPick.hsv(color)) }
    val now = ColorPick.follow(kept, color)
    var format by remember { mutableStateOf(ColorPick.Format.HEX) }
    var typed by remember { mutableStateOf<String?>(null) }             // kode yang belum selesai diketik
    var sampling by remember { mutableStateOf(false) }
    fun move(c: ColorPick.Hsv) { kept = c; typed = null; onPick(ColorPick.rgb(c)) }
    fun pick(rgb: Int) { typed = null; onPick(rgb) }

    Column(Modifier.widthIn(max = 520.dp).fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        ColorField(now, 190.dp) { move(it) }
        HueBar(now) { move(it) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).background(solid(color), CircleShape).border(1.dp, Color.White.copy(alpha = .16f), CircleShape))
            if (image.isNotEmpty()) PipetteButton(sampling) { sampling = !sampling }
            BasicTextField(
                typed ?: ColorPick.text(color, format),
                { t -> val c = ColorPick.clean(t, format); typed = c; ColorPick.parse(c, format)?.let(onPick) },
                Modifier.weight(1f).semantics { contentDescription = "Kode warna" }, singleLine = true, cursorBrush = SolidColor(Nn.Gold),
                textStyle = TextStyle(fontFamily = Jakarta, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (typed != null && ColorPick.parse(typed.orEmpty(), format) == null) Nn.RedT else Nn.Tx),
                decorationBox = { inner -> Box(Modifier.fillMaxWidth().height(40.dp).background(Nn.Bg.copy(alpha = .55f), Pill).border(1.dp, Nn.Line, Pill).padding(horizontal = 13.dp), Alignment.CenterStart) { inner() } },
            )
            CopyButton(color, format) { format = it; typed = null }
        }
        if (sampling) {
            val img by rememberImage(image, 520f)
            img?.let { ColorSampler(it) { c -> pick(c) } } ?: Text("Memuat gambar…", fontSize = 13.sp, color = Nn.Mu)
        }
        FlowRow(Modifier.fillMaxWidth().background(Nn.S2, RoundedCornerShape(18.dp)).padding(14.dp), Arrangement.spacedBy(12.dp), Arrangement.spacedBy(12.dp)) {
            PRESETS.forEach { p -> Dot(p, p == color and 0xFFFFFF) { pick(p) } }
        }
    }
}

@Composable
private fun PipetteButton(on: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Box(Modifier.size(40.dp).semantics { contentDescription = "Ambil warna dari banner"; selected = on }.press(src, CircleShape, onClick = onClick).background(if (on) Nn.Gold else if (src.hovered()) Nn.Line else Nn.S2, CircleShape), Alignment.Center) {
        PipetteIcon(if (on) Nn.Bg else Nn.Tx)
    }
}

/** Salin, dan pilihan bentuk kodenya, dalam satu tombol. */
@Composable
private fun CopyButton(color: Int, format: ColorPick.Format, onFormat: (ColorPick.Format) -> Unit) {
    val clip = LocalClipboardManager.current
    var open by remember { mutableStateOf(false) }
    val left = remember { MutableInteractionSource() }; val right = remember { MutableInteractionSource() }
    val a = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp); val b = RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        Box(Modifier.height(40.dp).press(left, a) { clip.setText(AnnotatedString(ColorPick.code(color, format))); Toasts.show("Kode warna disalin.") }.background(if (left.hovered()) Nn.Red.copy(alpha = .86f) else Nn.Red, a).padding(start = 16.dp, end = 12.dp), Alignment.Center) {
            Text("Copy", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
        }
        Box {
            Row(Modifier.height(40.dp).press(right, b) { open = true }.background(if (right.hovered()) Nn.Red.copy(alpha = .86f) else Nn.Red, b).padding(start = 11.dp, end = 11.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                Text(format.name, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                Ic("down", size = 14.dp, tint = Color.White)
            }
            if (open) Popup(Alignment.TopEnd, IntOffset(0, with(LocalDensity.current) { 46.dp.roundToPx() }), { open = false }, PopupProperties(focusable = true)) {
                Column(Modifier.width(120.dp).background(Nn.S2, RoundedCornerShape(14.dp)).border(1.dp, Nn.Line, RoundedCornerShape(14.dp)).padding(5.dp)) {
                    for (f in ColorPick.Format.entries) {
                        val src = remember { MutableInteractionSource() }; val shape = RoundedCornerShape(10.dp)
                        Box(Modifier.fillMaxWidth().height(38.dp).press(src, shape) { open = false; onFormat(f) }.background(if (src.hovered()) Nn.Line else Nn.S2, shape).padding(horizontal = 13.dp), Alignment.CenterStart) {
                            Text(f.name, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (f == format) Nn.Gold else Nn.Tx)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Dot(rgb: Int, on: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Box(
        Modifier.size(34.dp).semantics { contentDescription = ColorPick.text(rgb, ColorPick.Format.HEX); selected = on }.press(src, CircleShape, onClick = onClick)
            .background(solid(rgb), CircleShape).border(if (on) 3.dp else 1.dp, if (on) Color.White else Color.White.copy(alpha = .14f), CircleShape),
    )
}
