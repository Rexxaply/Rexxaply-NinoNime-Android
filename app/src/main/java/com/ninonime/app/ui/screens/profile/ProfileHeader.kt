package com.ninonime.app.ui.screens.profile

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.LevelInfo
import com.ninonime.app.data.Testers
import com.ninonime.app.data.Wallet
import com.ninonime.app.ui.common.NameText
import com.ninonime.app.ui.common.NnMenu
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.common.TesterPill
import com.ninonime.app.ui.common.lookOf
import com.ninonime.app.ui.screens.BannerVideoGate
import com.ninonime.app.ui.screens.CosmeticAvatar
import com.ninonime.app.ui.screens.Frames
import com.ninonime.app.ui.screens.RankEmblem
import com.ninonime.app.ui.screens.RankPill
import com.ninonime.app.ui.screens.VerifiedBadge
import com.ninonime.app.ui.theme.Nn

internal val FACE = 92.dp
private val RING = 106.dp
/** Banner turun sampai di antara foto dan nama. */
private val DROP = 8.dp

/** Banner: video, gambar, [still] (satu bingkai video), atau gradasi NinoNime bila kosong. */
@Composable
internal fun Banner(image: String, video: String, modifier: Modifier, still: ImageBitmap? = null) = Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF6B1B22), Color(0xFF2A1B3A), Color(0xFF1B2438))))) {
    if (image.isNotBlank()) AsyncImage(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    else if (still != null) Image(still, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    if (video.isNotBlank()) BannerVideoGate(video, Modifier.fillMaxSize())
}

/** Tepi bawah memudar bertahap sampai habis, jadi menyatu dengan warna halaman di belakangnya tanpa garis. */
private fun Modifier.softEnd() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    drawRect(Brush.verticalGradient(.40f to Color.Black, .56f to Color.Black.copy(alpha = .86f), .70f to Color.Black.copy(alpha = .55f), .84f to Color.Black.copy(alpha = .20f), .94f to Color.Black.copy(alpha = .05f), 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}

/** Foto berbingkai; tempatnya tetap seukuran [RING], bingkai besar boleh keluar sedikit. */
@Composable
internal fun Face(name: String, avatar: String, frame: String, exp: Long, role: String, eq: Equipped, modifier: Modifier = Modifier, hold: Boolean = false, animated: Boolean = true) {
    Box(modifier.size(RING), Alignment.Center) {
        Box(Modifier.requiredSize(RING).wrapContentSize(Alignment.Center, unbounded = true)) { CosmeticAvatar(name, avatar, frame, exp, role, eq.frame, FACE, animated = animated, hold = hold) }
    }
}

/** Banner setinggi [height] ditambah separuh foto, memudar ke bawah; fotonya duduk di bagian yang memudar. */
@Composable
internal fun BannerFace(image: String, video: String, height: Dp, still: ImageBitmap? = null, face: @Composable (Modifier) -> Unit) {
    Box(Modifier.fillMaxWidth().height(height + RING / 2 + DROP)) {
        Banner(image, video, Modifier.fillMaxSize().softEnd(), still)
        face(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = DROP))
    }
}

/** Nama dengan rank di sebelahnya (turun ke baris berikutnya bila namanya panjang), username, lalu bio. [own] = namanya memakai gaya nama sendiri. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Identity(name: String, username: String, verified: Boolean, role: String, lv: LevelInfo, mine: Boolean, bio: String = "", animated: Boolean = true, bioLines: Int = Int.MAX_VALUE, own: Boolean = mine) {
    val k = LocalProfileSkin.current
    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.height(36.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    NameText(name, lookOf("name", username, own), 25f, k.text, Modifier.weight(1f, fill = false), FontWeight.ExtraBold, letterSpacing = (-.4).sp, still = !animated)
                    if (verified) VerifiedBadge(20.dp)
                }
                Row(Modifier.height(36.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    RankEmblem(Frames.tierOf(lv.lv), lv.rank, size = 24.dp, animate = animated)
                    RankPill(lv.rank, lv.color, own = mine, animate = animated, height = 34.dp, emblem = false)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val mid = Modifier.align(Alignment.CenterVertically)
                if (username.isNotBlank()) Text("@$username", mid, color = k.soft, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (mine) Box(mid) { UidChip() }
                if (role == "developer" || role == "moderator") Box(mid) { Chip(if (role == "developer") "DEV" else "MOD", color = k.tint) }
                if (Testers.has(username)) TesterPill(mid, big = true)
            }
        }
        if (bio.isNotBlank()) Text(bio.trim(), color = k.text, fontSize = 14.5.sp, lineHeight = 21.sp, maxLines = bioLines, overflow = TextOverflow.Ellipsis)
    }
}

/** Nomor akun sendiri; ketuk untuk menyalin. */
@Composable
private fun UidChip() {
    val clip = LocalClipboardManager.current
    var code by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { code = runCatching { Wallet.topupCode() }.getOrNull() }
    code?.let { c -> Chip("UID $c", { clip.setText(AnnotatedString(c)); NnToast.show("UID disalin") }) }
}

/** Titik tiga di pojok banner: bagikan, kartu QR, bandingkan rekap ([onCompare] null = riwayatnya disembunyikan), dan ubah profil bila milik sendiri. */
@Composable
internal fun MoreButton(mine: Boolean, onEdit: () -> Unit, onShare: () -> Unit, onQr: () -> Unit, onCompare: (() -> Unit)?, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        BannerButton("Menu profil", onClick = { open = true }) { Ic("dots", Color.White, 21.dp) }
        NnMenu(open, { open = false }) {
            MenuLine("Share", { ShareIcon(Nn.Soft) }) { open = false; onShare() }
            MenuLine("Kartu QR", { Ic("grid", Nn.Soft) }) { open = false; onQr() }
            if (onCompare != null) MenuLine("Bandingkan rekap", { Ic("layers", Nn.Soft) }) { open = false; onCompare() }
            if (mine) MenuLine("Edit Profile", { Ic("pen", Nn.Soft) }) { open = false; onEdit() }
        }
    }
}

@Composable
private fun MenuLine(text: String, icon: @Composable () -> Unit, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp),
    Arrangement.spacedBy(13.dp), Alignment.CenterVertically,
) {
    Box(Modifier.size(20.dp), Alignment.Center) { icon() }
    Text(text, color = Nn.Tx, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
}
