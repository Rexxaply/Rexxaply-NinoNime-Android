package com.ninonime.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.ninonime.app.R
import com.ninonime.app.data.LevelInfo
import com.ninonime.app.data.PublicProfile
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

/** Kartu profil yang dibagikan sebagai gambar (banner, foto + bingkai, nama, level, statistik). Banner video tidak dipakai (hanya gambar/GIF). */
@Composable
private fun ProfileShareCard(me: PublicProfile, frame: String, lvi: LevelInfo, streak: Int?, days: Long?) {
    val shape = RoundedCornerShape(30.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Nn.Bg).border(1.dp, Color.White.copy(alpha = .08f), shape),
    ) {
        Box(Modifier.fillMaxWidth().height(150.dp)) {
            if (me.banner.isNotBlank()) AsyncImage(me.banner, null, Modifier.fillMaxWidth().height(150.dp), contentScale = ContentScale.Crop)
            else Box(Modifier.fillMaxWidth().height(150.dp).background(Brush.linearGradient(listOf(Nn.Red.copy(alpha = .55f), Nn.Gold.copy(alpha = .35f)))))
            Box(Modifier.fillMaxWidth().height(150.dp).background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Nn.Bg)))
            Box(Modifier.align(Alignment.BottomCenter).offset(y = 46.dp)) { FrameAvatar(me.name, me.avatar, frame, me.exp, me.role, 92.dp) }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.height(54.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(me.name, color = Nn.Tx, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (me.verified) VerifiedBadge(20.dp)
            }
            if (me.username.isNotBlank()) Text("@${me.username}", color = Nn.Mu, fontSize = 13.sp)
            RankPill(lvi.rank, lvi.color, Modifier.height(28.dp))
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(20.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(20.dp)).padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShareStat("star", Nn.Gold, "${lvi.lv}", "LEVEL", Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(30.dp).background(Nn.Line))
                ShareStat("sparkle", Color(0xFFA78BFA), fmtExp(me.exp), "EXP", Modifier.weight(1.3f))
                Box(Modifier.width(1.dp).height(30.dp).background(Nn.Line))
                ShareStat("flame", Color(0xFFFF8A3D), if (streak != null) "$streak" else "—", "STREAK", Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(30.dp).background(Nn.Line))
                ShareStat("cal", Color(0xFF34D399), if (days != null) "$days" else "—", "HARI AKUN", Modifier.weight(1.25f))
            }
            Image(painterResource(R.drawable.logo), "NinoNime", Modifier.padding(top = 8.dp).height(34.dp))
        }
    }
}

@Composable
private fun ShareStat(icon: String, tint: Color, value: String, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(NnIcons.get(icon, 2f), null, tint = tint, modifier = Modifier.size(14.dp))
            Text(value, color = Nn.Tx, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
        Text(label, color = Nn.Mu, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun ShareBtn(text: String, icon: String, filled: Boolean, busy: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(CircleShape).then(if (filled) Modifier.background(Nn.Red) else Modifier.background(Nn.S1).border(1.dp, Nn.Line, CircleShape))
            .clickable(enabled = !busy, onClick = onClick).padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) CircularProgressIndicator(color = Nn.Tx, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        else {
            Icon(NnIcons.get(icon, 2.2f), null, tint = if (filled) Color.White else Nn.Tx, modifier = Modifier.size(18.dp))
            Text(text, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = if (filled) Color.White else Nn.Tx, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

/** Pratinjau kartu profil + Bagikan gambar / Simpan ke galeri / Bagikan tautan. Memakai pembantu yang sama dengan Rekap (RecapShare.kt). */
@Composable
internal fun ProfileShareDialog(me: PublicProfile, frame: String, lvi: LevelInfo, streak: Int?, days: Long?, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    var busy by remember { mutableStateOf(false) }
    var code by remember(me.uid) { mutableStateOf<String?>(null) }
    LaunchedEffect(me.uid) { code = com.ninonime.app.data.ShareLink.code(me.uid) }
    val link = code?.let { com.ninonime.app.data.ShareLink.url(it) }
    val who = if (me.username.isNotBlank()) "${me.name} (@${me.username})" else me.name
    val text = "Lihat profil $who di NinoNime, Level ${lvi.lv}." + (link?.let { "\n$it" } ?: "")
    fun run(action: suspend (android.graphics.Bitmap) -> Unit) {
        if (busy || code == null) return
        busy = true
        scope.launch {
            runCatching { action(storyBitmap(captureCard(layer))) }.onFailure { NnToast.show(it.message ?: "Gagal membuat gambar profil.") }
            busy = false
        }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(28.dp)).background(Nn.S1).verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }) { ProfileShareCard(me, frame, lvi, streak, days) }
            ShareBtn("Bagikan gambar", "send", true, busy || code == null) { run { bmp -> shareImage(ctx, bmp, text, "profil-ninonime.png", "Bagikan profil") } }
            ShareBtn("Simpan ke galeri", "image", false, busy || code == null) {
                run { bmp ->
                    val ok = saveToGallery(ctx, bmp, "NinoNime-Profil-${me.username.ifBlank { "profil" }}")
                    NnToast.show(if (ok) "Tersimpan di galeri (Pictures/NinoNime)." else "Simpan butuh Android 10 ke atas. Pakai Bagikan.")
                }
            }
            ShareBtn("Bagikan tautan saja", "msg", false, busy || code == null) {
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, text) }
                runCatching { ctx.startActivity(android.content.Intent.createChooser(send, "Bagikan profil").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            Text("Gambar dibagikan 9:16, pas untuk story. Tautan membuka profilmu di aplikasi NinoNime.", fontSize = 12.sp, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}
