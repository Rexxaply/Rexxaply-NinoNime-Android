package com.ninonime.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.BuildConfig
import com.ninonime.app.R
import com.ninonime.app.data.AppIcon
import com.ninonime.app.data.AppIcons
import com.ninonime.app.data.AppMood
import com.ninonime.app.data.Chime
import com.ninonime.app.data.ChimeEvent
import com.ninonime.app.data.Chimes
import com.ninonime.app.data.IconMood
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import kotlin.math.roundToInt

/** Gambar ikon seperti di layar utama: kanvas ikon Android 108 bagian dan yang terlihat 72 di tengahnya. */
@Composable
private fun IconArt(i: AppIcon, modifier: Modifier) = Box(modifier) {
    val zoom = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.5f; scaleY = 1.5f }
    if (i == AppIcon.ASLI) { Box(Modifier.fillMaxSize().background(colorResource(R.color.ic_launcher_bg))); Image(painterResource(R.mipmap.ic_launcher_foreground), null, zoom, contentScale = ContentScale.Crop) }
    else Image(painterResource(i.art), null, zoom, contentScale = ContentScale.Crop)
}

/** Akun > Tampilan > Ikon aplikasi. */
@Composable
internal fun IconPage() = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val cols = (maxWidth / 104.dp).toInt().coerceIn(3, 7)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        MoodSwitches()
        Text(
            if (AppMood.auto) "Pilih ikon untuk hari biasa. Ikonnya berganti begitu kamu keluar dari NinoNime." else "Ikonnya berganti begitu kamu keluar dari NinoNime.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp),
        )
        for (g in listOf("Maskot", "Kostum", "Hari besar", "Logo")) {
            Text(g, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            for (row in AppIcon.entries.filter { it.group == g }.chunked(cols)) Row(Modifier.fillMaxWidth()) {
                for (i in row) IconCell(i, AppIcons.now == i, Modifier.weight(1f))
                repeat(cols - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** Ikon yang berubah sendiri dan sapaan saat lama tidak dibuka. */
@Composable
private fun MoodSwitches() {
    val ctx = LocalContext.current.applicationContext
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1)) {
        MoodRow("Ikon berubah sendiri", "Ngantuk di malam hari, berganti di hari besar, dan ngambek kalau kamu lama tidak mampir", AppMood.auto) { AppMood.chooseAuto(it) }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
        MoodRow("Nino boleh memanggil", "Notifikasi kalau kamu lama tidak membuka NinoNime", AppMood.calls) { AppMood.chooseCalls(it) }
        if (BuildConfig.DEV) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
            // hanya di NinoNime Dev: melihat sapaannya tanpa menunggu berhari-hari
            var n by remember { mutableIntStateOf(0) }
            Text("Coba sapaan ke-${n + 1}", color = Nn.Gold, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth().clickable { AppMood.call(ctx, n); n = (n + 1) % IconMood.CALLS.size }.padding(16.dp))
        }
    }
}

@Composable
private fun MoodRow(title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(sub, style = MaterialTheme.typography.bodySmall)
        }
        NnToggle(on, onChange)
    }

@Composable
private fun IconCell(i: AppIcon, on: Boolean, modifier: Modifier) {
    val haptic = LocalHapticFeedback.current; val shape = RoundedCornerShape(21.dp)
    val ring by animateColorAsState(if (on) Nn.Gold else Color.Transparent, label = "ikon")
    val grow by animateFloatAsState(if (on) 1f else .94f, spring(dampingRatio = .55f, stiffness = 380f), label = "ikon")
    Column(
        modifier.semantics { selected = on }.clickable(remember { MutableInteractionSource() }, null) {
            if (!on) { AppIcons.choose(i); haptic.performHapticFeedback(HapticFeedbackType.LongPress); NnToast.show("Ikon ${i.label} dipilih") }
        }.padding(vertical = 4.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(88.dp).graphicsLayer { scaleX = grow; scaleY = grow }.border(2.5.dp, ring, RoundedCornerShape(26.dp)).padding(6.dp).clip(shape)) { IconArt(i, Modifier.fillMaxSize()) }
        Text(i.label, color = if (on) Nn.Tx else Nn.Mu, fontSize = 12.5.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 1)
    }
}

/** Akun > Tampilan > Suara. Mengetuk pilihan langsung membunyikannya. */
@Composable
internal fun SoundPage() = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text("Mengikuti volume HP, dan diam selama kamu menonton.", style = MaterialTheme.typography.bodySmall)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Volume", style = MaterialTheme.typography.titleSmall)
            Text(if (Chimes.volume == 0) "Mati" else "${Chimes.volume}%", color = Nn.Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            Chimes.volume.toFloat(), { Chimes.slide(it.roundToInt()) }, Modifier.fillMaxWidth().semantics { contentDescription = "Volume suara aplikasi" }, valueRange = 0f..100f, onValueChangeFinished = { Chimes.settle() },
            colors = SliderDefaults.colors(thumbColor = Nn.Gold, activeTrackColor = Nn.Gold, inactiveTrackColor = Nn.S2),
        )
    }
    for (e in ChimeEvent.entries) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).padding(vertical = 14.dp), Arrangement.spacedBy(10.dp)) {
        Text(e.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp))
        // pilihan yang sedang dipakai langsung terlihat walau letaknya jauh di kanan
        val scroll = rememberScrollState(); var at by remember { mutableIntStateOf(-1) }
        LaunchedEffect(at >= 0) { if (at > 0) scroll.scrollTo(at) }
        Row(Modifier.horizontalScroll(scroll).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            for (c in Chime.entries) {
                val on = Chimes.of(e) == c
                Text(
                    c.label, color = if (on) Color(0xFF14100A) else Nn.Soft, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
                    modifier = Modifier.then(if (on && at < 0) Modifier.onPlaced { at = it.positionInParent().x.toInt() } else Modifier).semantics { selected = on }.clip(CircleShape).background(if (on) Nn.Gold else Nn.S2).clickable { Chimes.choose(e, c) }.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
    }
}
