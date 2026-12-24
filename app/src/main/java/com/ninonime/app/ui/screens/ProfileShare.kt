package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ninonime.app.data.LevelInfo
import com.ninonime.app.data.PublicProfile
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.screens.profile.ShareCard
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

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
internal fun ProfileShareDialog(me: PublicProfile, frame: String, lvi: LevelInfo, streak: Int?, days: Long?, eq: com.ninonime.app.data.Equipped = com.ninonime.app.data.Equipped(), onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    var busy by remember { mutableStateOf(false) }
    var code by remember(me.uid) { mutableStateOf<String?>(null) }
    LaunchedEffect(me.uid) { code = com.ninonime.app.data.ShareLink.code(me.uid) }
    // banner video tidak bisa jadi gambar → ambil satu bingkai (detik ke-1) supaya kartu tetap punya banner
    var bannerFrame by remember(me.uid) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    val needFrame = me.banner.isBlank() && me.bannerVideo.isNotBlank()
    var frameDone by remember(me.uid) { mutableStateOf(!needFrame) }
    LaunchedEffect(me.bannerVideo) {
        if (!needFrame) return@LaunchedEffect
        bannerFrame = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val r = android.media.MediaMetadataRetriever()
            try {
                r.setDataSource(me.bannerVideo, HashMap<String, String>())
                r.getFrameAtTime(1_000_000L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.asImageBitmap()
            } catch (e: Exception) { null } finally { runCatching { r.release() } }
        }
        frameDone = true
    }
    val ready = code != null && frameDone
    val link = code?.let { com.ninonime.app.data.ShareLink.url(it) }
    val who = if (me.username.isNotBlank()) "${me.name} (@${me.username})" else me.name
    val text = "Lihat profil $who di NinoNime, Level ${lvi.lv}." + (link?.let { "\n$it" } ?: "")
    fun run(action: suspend (android.graphics.Bitmap) -> Unit) {
        if (busy || !ready) return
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
            Box(Modifier.drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }) { ShareCard(me, frame, lvi, streak, days, bannerFrame, eq) }
            ShareBtn("Bagikan gambar", "send", true, busy || !ready) { run { bmp -> shareImage(ctx, bmp, text, "profil-ninonime.png", "Bagikan profil") } }
            ShareBtn("Simpan ke galeri", "image", false, busy || !ready) {
                run { bmp ->
                    val ok = saveToGallery(ctx, bmp, "NinoNime-Profil-${me.username.ifBlank { "profil" }}")
                    NnToast.show(if (ok) "Tersimpan di galeri (Pictures/NinoNime)." else "Simpan butuh Android 10 ke atas. Pakai Bagikan.")
                }
            }
            ShareBtn("Bagikan tautan saja", "msg", false, busy || !ready) {
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, text) }
                runCatching { ctx.startActivity(android.content.Intent.createChooser(send, "Bagikan profil").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            Text("Gambar dibagikan 9:16, pas untuk story. Tautan membuka profilmu di aplikasi NinoNime.", fontSize = 12.sp, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}
