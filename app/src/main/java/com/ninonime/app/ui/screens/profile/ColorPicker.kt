package com.ninonime.app.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.ColorPick
import com.ninonime.app.ui.common.ColorField
import com.ninonime.app.ui.common.ColorSampler
import com.ninonime.app.ui.common.HueBar
import com.ninonime.app.ui.common.NnMenu
import com.ninonime.app.ui.common.NnMenuItem
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.common.PipetteIcon
import com.ninonime.app.ui.theme.Jakarta
import com.ninonime.app.ui.theme.Nn

private val PRESETS = intArrayOf(0xE0242B, 0xF2B33D, 0xFF8A3D, 0x34D399, 0x06B6D4, 0x38BDF8, 0x6366F1, 0xA78BFA, 0xEC4899, 0x94A3B8)
private fun solid(rgb: Int) = Color(0xFF000000.toInt() or rgb)

/**
 * Pemilih warna: bidang warna, bilah rona, ambil warna dari gambar, kode yang bisa diketik dan disalin (HEX, RGB, HSL), dan warna siap pakai.
 * [color] = warna yang sedang dipakai (0xRRGGBB). [video] dan [image] = banner atau foto untuk alat ambil warna; kosong = alatnya tidak tampil.
 */
@Composable
internal fun ColorPicker(color: Int, video: String, image: String, onPick: (Int) -> Unit) {
    var kept by remember { mutableStateOf(ColorPick.hsv(color)) }
    val now = ColorPick.follow(kept, color)
    var format by rememberSaveable { mutableStateOf(ColorPick.Format.HEX) }
    var typed by remember { mutableStateOf<String?>(null) }             // kode yang belum selesai diketik
    var sampling by remember { mutableStateOf(false) }
    fun move(c: ColorPick.Hsv) { kept = c; typed = null; onPick(ColorPick.rgb(c)) }
    fun pick(rgb: Int) { typed = null; onPick(rgb) }

    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        ColorField(now, 176.dp) { move(it) }
        HueBar(now) { move(it) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).background(solid(color), CircleShape).border(1.dp, Color.White.copy(alpha = .16f), CircleShape))
            if (video.isNotBlank() || image.isNotBlank()) Box(
                Modifier.size(38.dp).clip(CircleShape).background(if (sampling) Nn.Gold else Nn.S2).clickable { sampling = !sampling }.semantics { contentDescription = "Ambil warna dari banner" }, Alignment.Center,
            ) { PipetteIcon(if (sampling) Color(0xFF0B1018) else Nn.Tx, 17.dp) }
            BasicTextField(
                typed ?: ColorPick.text(color, format),
                { t -> val c = ColorPick.clean(t, format); typed = c; ColorPick.parse(c, format)?.let(onPick) },
                Modifier.weight(1f).semantics { contentDescription = "Kode warna" }, singleLine = true, cursorBrush = SolidColor(Nn.Gold),
                textStyle = TextStyle(fontFamily = Jakarta, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (typed != null && ColorPick.parse(typed.orEmpty(), format) == null) Color(0xFFFF6B70) else Nn.Tx),
                decorationBox = { inner -> Box(Modifier.fillMaxWidth().height(38.dp).background(Nn.Bg, CircleShape).border(1.dp, Nn.Line, CircleShape).padding(horizontal = 12.dp), Alignment.CenterStart) { inner() } },
            )
            CopyButton(color, format) { format = it; typed = null }
        }
        if (sampling) Sampler(video, image) { pick(it) }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S2).horizontalScroll(rememberScrollState()).padding(14.dp), Arrangement.spacedBy(12.dp)) {
            for (p in PRESETS) {
                val on = p == color and 0xFFFFFF
                Box(Modifier.size(34.dp).clip(CircleShape).background(solid(p)).border(if (on) 3.dp else 1.dp, if (on) Nn.Tx else Color.White.copy(alpha = .12f), CircleShape).clickable { pick(p) }.semantics { contentDescription = ColorPick.text(p, ColorPick.Format.HEX) })
            }
        }
    }
}

/** Salin, dan pilihan bentuk kodenya, dalam satu tombol. */
@Composable
private fun CopyButton(color: Int, format: ColorPick.Format, onFormat: (ColorPick.Format) -> Unit) {
    val clip = LocalClipboardManager.current
    var open by remember { mutableStateOf(false) }
    val ink = Color(0xFF0B1018)
    Row(Modifier.height(38.dp).clip(CircleShape).background(Nn.Gold), verticalAlignment = Alignment.CenterVertically) {
        Text("Copy", Modifier.clickable { clip.setText(AnnotatedString(ColorPick.code(color, format))); NnToast.show("Kode warna disalin") }.padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), color = ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        Box(Modifier.width(1.dp).height(38.dp).background(ink.copy(alpha = .28f)))
        Box {
            Row(Modifier.clickable { open = true }.padding(start = 9.dp, end = 9.dp, top = 10.dp, bottom = 10.dp), Arrangement.spacedBy(3.dp), Alignment.CenterVertically) {
                Text(format.name, color = ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                Ic("down", ink, 13.dp)
            }
            NnMenu(open, { open = false }) { for (f in ColorPick.Format.entries) NnMenuItem(f.name, { open = false; onFormat(f) }, selected = f == format) }
        }
    }
}

/** Banner atau foto sendiri: ketuk atau geser untuk mengambil warnanya. */
@Composable
private fun Sampler(video: String, image: String, onPick: (Int) -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val got by produceState<Result<ImageBitmap>?>(null, video, image) { value = ProfileColors.picture(ctx, video, image)?.asImageBitmap()?.let { Result.success(it) } ?: Result.failure(Exception()) }
    val img = got?.getOrNull()
    if (img != null) ColorSampler(img, onPick = onPick)
    else Text(if (got == null) "Memuat gambar…" else "Gambarnya belum bisa dimuat.", color = Nn.Mu, fontSize = 12.sp)
}
