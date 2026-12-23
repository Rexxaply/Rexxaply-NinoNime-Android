package com.ninonime.app.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.ninonime.app.data.Wallet
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.screens.BannerVideoGate
import com.ninonime.app.ui.screens.CosmeticAvatar
import com.ninonime.app.ui.screens.Frames
import com.ninonime.app.ui.screens.RankEmblem
import com.ninonime.app.ui.screens.RankPill
import com.ninonime.app.ui.screens.VerifiedBadge

internal val FACE = 92.dp
private val RING = 106.dp

/** Banner: video, gambar, atau gradasi NinoNime bila kosong. */
@Composable
internal fun Banner(image: String, video: String, modifier: Modifier) = Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF6B1B22), Color(0xFF2A1B3A), Color(0xFF1B2438))))) {
    if (image.isNotBlank()) AsyncImage(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    if (video.isNotBlank()) BannerVideoGate(video, Modifier.fillMaxSize())
}

/** Foto berbingkai di dalam lubang seukuran [RING] yang warnanya sama dengan kartu. Bingkai besar boleh keluar dari lubangnya. */
@Composable
internal fun Face(name: String, avatar: String, frame: String, exp: Long, role: String, eq: Equipped, modifier: Modifier = Modifier, hold: Boolean = false, animated: Boolean = true) {
    Box(modifier.size(RING).background(LocalProfileSkin.current.top, CircleShape), Alignment.Center) {
        Box(Modifier.requiredSize(RING).wrapContentSize(Alignment.Center, unbounded = true)) { CosmeticAvatar(name, avatar, frame, exp, role, eq.frame, FACE, animated = animated, hold = hold) }
    }
}

/** Banner dengan foto yang menimpa tepi bawahnya. [under] = lapisan di atas banner tetapi di bawah foto, [over] = tombolnya. */
@Composable
internal fun BannerFace(image: String, video: String, height: Dp, face: @Composable (Modifier) -> Unit, under: @Composable () -> Unit = {}, over: @Composable BoxScope.() -> Unit = {}) {
    Box(Modifier.fillMaxWidth().height(height + RING / 2)) {
        Banner(image, video, Modifier.fillMaxWidth().height(height))
        under()
        face(Modifier.align(Alignment.BottomStart).padding(start = 14.dp))
        over()
    }
}

/** Nama, username, rank, dan lencana. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Identity(name: String, username: String, verified: Boolean, role: String, lv: LevelInfo, mine: Boolean, animated: Boolean = true) {
    val k = LocalProfileSkin.current
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(name, Modifier.weight(1f, fill = false), color = k.text, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-.4).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (verified) VerifiedBadge(20.dp)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (username.isNotBlank()) Text("@$username", Modifier.weight(1f, fill = false), color = k.soft, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (mine) UidChip()
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                RankEmblem(Frames.tierOf(lv.lv), lv.rank, size = 26.dp, animate = animated)
                RankPill(lv.rank, lv.color, own = mine, animate = animated, height = 36.dp, emblem = false)
            }
            if (role == "developer" || role == "moderator") Box(Modifier.height(36.dp), Alignment.Center) { Chip(if (role == "developer") "DEV" else "MOD", color = k.tint) }
        }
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

/** Edit Profile dan Share; di profil orang lain hanya Share. */
@Composable
internal fun Actions(mine: Boolean, onEdit: () -> Unit, onShare: () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
    if (mine) WideButton("Edit Profile", Modifier.weight(1f), main = true, icon = { Ic("pen", it) }, onClick = onEdit)
    WideButton("Share", Modifier.weight(1f), main = !mine, icon = { ShareIcon(it) }, onClick = onShare)
}
