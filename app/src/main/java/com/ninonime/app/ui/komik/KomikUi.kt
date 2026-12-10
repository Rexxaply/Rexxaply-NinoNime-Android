package com.ninonime.app.ui.komik

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ninonime.app.data.AppMode
import com.ninonime.app.data.komik.KOMIK_SOURCES
import com.ninonime.app.data.komik.KomikDirect
import com.ninonime.app.data.komik.KomikImg
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.ui.screens.ChatButton
import com.ninonime.app.ui.screens.NotifBell
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/** Sampul komik: dimuat langsung dari situs asal dengan Referer yang cocok (tidak lewat Supabase). */
@Composable
fun KomikCover(url: String, src: String, title: String, modifier: Modifier = Modifier) {
    val real = KomikImg.direct(url)
    if (real.isEmpty()) {
        Box(modifier.background(Nn.S2), contentAlignment = Alignment.Center) {
            Text(title.trim().take(1).uppercase().ifEmpty { "?" }, color = Nn.Mu, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
        }
        return
    }
    val ctx = LocalContext.current
    val req = ImageRequest.Builder(ctx).data(real).apply { if (src == "shinigami") addHeader("Referer", KomikDirect.REFERER) }.crossfade(true).build()
    AsyncImage(req, contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)
}

/** Kartu komik di grid. */
@Composable
fun KomikCard(item: KomikItem, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(12.dp)).background(Nn.S2)) {
            KomikCover(item.cover, item.src, item.title, Modifier.fillMaxSize())
            if (item.score.isNotEmpty() || item.type.isNotEmpty()) Box(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))).padding(8.dp, 18.dp, 8.dp, 6.dp),
            ) {
                Text(listOf(item.type.replaceFirstChar { it.uppercase() }, if (item.score.isNotEmpty()) "★ ${item.score}" else "").filter { it.isNotEmpty() }.joinToString(" · "), color = Color.White, fontSize = 11.sp, maxLines = 1)
            }
        }
        Text(item.title, color = Nn.Tx, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp))
    }
}

/** Chip pilihan (sumber, tipe, status, urutan). */
@Composable
fun KomikChip(label: String, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        label, color = if (on) Nn.RedT else Nn.Mu, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
        modifier = Modifier.clip(shape).background(if (on) Color(0x29E0242B) else Nn.S1).border(BorderStroke(1.dp, if (on) Color(0x66E0242B) else Nn.Line), shape).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
        maxLines = 1,
    )
}

@Composable
fun SourceChips(cur: String, onPick: (String) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(0.dp)) {
        items(KOMIK_SOURCES, key = { it.id }) { s -> KomikChip(s.name, s.id == cur) { onPick(s.id) } }
    }
}

/** Kepala Mode Baca: logo kata "Ninokuu", tombol Beralih ke NinoNime, Chat Publik (layar chat NinoNime yang sama), lonceng. */
@Composable
fun KomikHeader(title: String = "Ninokuu") {
    Column {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Nn.Tx, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ChatButton(); NotifBell()
        }
    }
    SwitchModeButton("Beralih ke NinoNime", modifier = Modifier.padding(top = 12.dp))
    }
}

/** Tombol beralih mode (dipakai di Beranda NinoNime dan Beranda Ninokuu). */
@Composable
fun SwitchModeButton(label: String, modifier: Modifier = Modifier, soonBadge: Boolean = false) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.height(42.dp).clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable { AppMode.requestSwitch() }.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(NnIcons.get("refresh", 2f), null, tint = Nn.Gold, modifier = Modifier.size(16.dp))
        Text(label, color = Nn.Tx, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        if (soonBadge && !com.ninonime.app.data.komik.KomikConfig.open) Text(
            "Segera hadir", color = Nn.Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x26F2B33D)).padding(horizontal = 7.dp, vertical = 2.dp), maxLines = 1,
        )
    }
}

@Composable
fun KomikLoading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp)) }
}

@Composable
fun KomikMessage(text: String, retry: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, color = Nn.Mu, fontSize = 13.sp)
        if (retry != null) {
            Spacer(Modifier.height(10.dp))
            Text("Coba lagi", color = Nn.Gold, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(CircleShape).clickable(onClick = retry).padding(horizontal = 14.dp, vertical = 8.dp))
        }
    }
}
