package com.ninonime.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AppMode
import com.ninonime.app.data.Supa
import com.ninonime.app.data.cast.CastFound
import com.ninonime.app.data.cast.CastPc
import com.ninonime.app.data.cast.CastStore
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Di bawah video: tombol "Cast ke PC", dan selama cast menjadi remote (nama PC, volume, berhenti). */
@Composable
internal fun CastCard(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    val pc = CastHost.pc
    val busy = CastHost.busy
    if (pc == null) {
        Row(
            modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable(enabled = busy == null) { CastHost.start() }
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(PIcons.get("cast"), null, tint = Nn.Gold, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text("Putar di PC", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx)
                Text(busy ?: CastHost.ready?.let { "${it.name} siap, lanjut di sana dari menit ini" } ?: "Lanjutkan video ini di layar PC", fontSize = 11.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (busy != null) CircularProgressIndicator(Modifier.size(18.dp), color = Nn.Red, strokeWidth = 2.dp)
        }
        return
    }
    Column(modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Gold.copy(alpha = .45f), shape).padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(PIcons.get("cast"), null, tint = Nn.Gold, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text("Diputar di PC", fontSize = 11.5.sp, color = Nn.Mu)
                Text(pc.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                "Putar di HP", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Nn.Red).clickable { PlayerHost.castEnd(play = true) }.padding(horizontal = 16.dp, vertical = 9.dp),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val muted = CastHost.remote?.muted == true
            Icon(
                PIcons.get(if (muted || CastHost.volume == 0) "mute" else "vol"), if (muted) "Nyalakan suara PC" else "Senyapkan PC", tint = if (muted) Nn.RedT else Nn.Soft,
                modifier = Modifier.clip(CircleShape).clickable(enabled = CastHost.remote?.full != null) { CastHost.chooseMute(!muted) }.padding(6.dp).size(18.dp),
            )
            Slider(
                CastHost.volume.toFloat(), { CastHost.previewVolume(it.roundToInt()) }, valueRange = 0f..100f, modifier = Modifier.weight(1f),
                onValueChangeFinished = { CastHost.chooseVolume(CastHost.volume) },
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Nn.Red, inactiveTrackColor = Nn.S2),
            )
            Text("${CastHost.volume}", fontSize = 12.sp, color = Nn.Mu)
        }
        CastRemote()
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 14.dp)) {
                Text("Selalu putar di PC", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx)
                Text("Video yang dibuka langsung tampil di PC yang menyala", fontSize = 11.5.sp, color = Nn.Mu)
            }
            Switch(
                CastHost.auto, { CastHost.chooseAuto(it) },
                colors = SwitchDefaults.colors(checkedTrackColor = Nn.Red, checkedThumbColor = Color.White, uncheckedTrackColor = Nn.S2, uncheckedThumbColor = Nn.Mu, uncheckedBorderColor = Nn.Line),
            )
        }
    }
}

/** Kendali layar PC: layar penuh, kunci jendela, subtitle, audio. Tidak tampil untuk NinoNime PC versi lama. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CastRemote() {
    val r = CastHost.remote ?: return
    val full = r.full ?: return
    var pick by remember { mutableStateOf<String?>(null) }
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RemoteChip(PIcons.get(if (full) "unfull" else "full"), if (full) "Jendela" else "Layar penuh", false) { CastHost.chooseFull(!full) }
        RemoteChip(NnIcons.get("lock", 2.2f), if (r.locked) "Buka kunci" else "Kunci jendela", r.locked) { CastHost.chooseLock(!r.locked) }
        r.pinned?.let { on -> RemoteChip(PIcons.get("pin"), if (on) "Lepas sematan" else "Selalu di atas", on) { CastHost.choosePin(!on) } }
        if (r.subs.isNotEmpty()) RemoteChip(PIcons.get("cc"), "Subtitle", r.subs.any { it.selected }) { pick = "sub" }
        if (r.audios.size > 1) RemoteChip(PIcons.get("audio"), "Audio", false) { pick = "audio" }
    }
    val p = pick ?: return
    NnSheet({ pick = null }) {
        SheetTitle(if (p == "sub") "Subtitle" else "Audio", "Berlaku untuk video di PC")
        Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            if (p == "sub") Option("Mati", null, r.subs.none { it.selected }) { CastHost.chooseSub(0); pick = null }
            (if (p == "sub") r.subs else r.audios).forEach { t ->
                Option(t.label, null, t.selected) { if (p == "sub") CastHost.chooseSub(t.id) else CastHost.chooseAudio(t.id); pick = null }
            }
        }
    }
}

@Composable
private fun RemoteChip(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) = Row(
    Modifier.clip(RoundedCornerShape(50)).background(Nn.S2).clickable(onClick = onClick).padding(horizontal = 13.dp, vertical = 9.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
) {
    Icon(icon, null, tint = if (on) Nn.Gold else Nn.Soft, modifier = Modifier.size(16.dp))
    Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (on) Nn.Gold else Nn.Tx, maxLines = 1)
}

/** Pengganti gambar video di HP selama diputar di PC. Kendali pemutar tetap digambar di atasnya. */
@Composable
internal fun CastBackdrop(a: Anime, mini: Boolean) {
    Box(Modifier.fillMaxSize().background(Nn.Bg)) {
        CoverImage(a.cover, a.title, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Nn.Bg.copy(alpha = .78f)))
        Row(
            Modifier.align(if (mini) Alignment.Center else Alignment.TopCenter).padding(top = if (mini) 0.dp else 50.dp, start = 12.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(PIcons.get("cast"), null, tint = Nn.Gold, modifier = Modifier.size(15.dp))
            Text(CastHost.pc?.name ?: "PC", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Lembar pilih PC: yang sudah dipasangkan tinggal diketuk, yang baru meminta kode dari layar PC. */
@Composable
internal fun CastSheet(onDismiss: () -> Unit) = NnSheet(onDismiss) {
    var found by remember { mutableStateOf<List<CastFound>>(emptyList()) }
    var known by remember { mutableStateOf(CastStore.all()) }
    var target by remember { mutableStateOf<CastFound?>(null) }
    LaunchedEffect(target == null) {
        while (target == null) { found = CastHost.discover(); known = CastStore.all(); delay(1_500) }
    }
    Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()).imePadding()) {
        val t = target
        if (t != null) CodePage(t) { target = null } else {
            SheetTitle("Putar di PC", CastHost.busy ?: "HP dan PC harus di WiFi yang sama")
            found.forEach { f ->
                val pc = known.firstOrNull { it.id == f.id }
                Option(f.name, if (pc != null) "Sudah terhubung, ketuk untuk memutar" else "Ketuk untuk memasangkan", false) {
                    if (pc != null) CastHost.connect(pc.copy(host = f.host, port = f.port, name = f.name)) else target = f
                }
            }
            if (found.isEmpty()) Row(Modifier.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(18.dp), color = Nn.Red, strokeWidth = 2.dp)
                Text("Mencari PC… Pastikan NinoNime PC sudah terbuka di Windows dan diizinkan di firewall.", fontSize = 12.5.sp, color = Nn.Mu)
            }
            if (known.isNotEmpty()) Saved(known) { CastHost.forget(it); known = CastStore.all() }
        }
    }
}

@Composable
private fun Saved(l: List<CastPc>, onForget: (CastPc) -> Unit) {
    Text("Tersimpan di HP ini", color = Nn.Mu, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp, bottom = 2.dp))
    l.forEach { pc ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(pc.name, color = Nn.Tx, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("Lupakan", color = Nn.RedT, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onForget(pc) }.padding(10.dp))
        }
    }
}

@Composable
private fun CodePage(f: CastFound, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(250); runCatching { focus.requestFocus() } }
    Text(
        "Kembali", color = Nn.RedT, fontSize = 13.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !busy, onClick = onBack).padding(vertical = 6.dp),
    )
    SheetTitle("Masukkan kode", "Kode 6 angka tampil di layar ${f.name}. Belum tampil? " + if (f.desktop) "Di NinoNime PC buka Akun, lalu Hubungkan HP." else "Klik ikon NinoNime di dekat jam, lalu Pasangkan HP.")
    val shape = RoundedCornerShape(14.dp)
    BasicTextField(
        code,
        { v ->
            if (busy) return@BasicTextField
            code = v.filter { it in '0'..'9' }.take(6); err = null
            if (code.length == 6) {
                busy = true
                scope.launch { try { err = CastHost.pair(f, code); if (err != null) code = "" } finally { busy = false } }
            }
        },
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), cursorBrush = SolidColor(Nn.Red),
        textStyle = TextStyle(color = Nn.Tx, fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = 8.sp, textAlign = TextAlign.Center),
        modifier = Modifier.fillMaxWidth().focusRequester(focus).clip(shape).background(Nn.S1).border(1.dp, if (err != null) Nn.RedT else Nn.Line, shape).padding(vertical = 14.dp),
    )
    Row(Modifier.padding(top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (busy) CircularProgressIndicator(Modifier.size(16.dp), color = Nn.Red, strokeWidth = 2.dp)
        Text(err ?: if (busy) "Memasangkan…" else "Cukup sekali. Berikutnya tinggal ketuk Putar di PC.", fontSize = 12.5.sp, color = if (err != null) Nn.RedT else Nn.Mu)
    }
}

/** Tiap aplikasi tampil lagi: sambung ke video yang masih diputar di PC (lihat [CastHost.restore]). */
@Composable
internal fun CastRestore() {
    val owner = LocalLifecycleOwner.current
    val uid = Supa.session?.userId
    DisposableEffect(owner, uid, AppMode.read) {
        val ob = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_START) { CastHost.restore(); CastHost.visible(true) } else if (e == Lifecycle.Event.ON_STOP) CastHost.visible(false) }
        owner.lifecycle.addObserver(ob)      // dipanggil langsung juga bila aplikasi sudah tampil
        onDispose { owner.lifecycle.removeObserver(ob) }
    }
}
