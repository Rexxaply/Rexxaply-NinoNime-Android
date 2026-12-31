package com.ninonime.app.ui.komik

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.cover.ComicImage
import com.ninonime.app.data.komik.KomikHistItem
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.komik.KomikReader
import com.ninonime.app.data.komik.KomikTime
import com.ninonime.app.data.komik.newChapters
import com.ninonime.app.ui.common.edgeToEdge
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/** Baris Lanjut baca: isinya sama dengan di PC. Satu komik memenuhi lebar layar (kecuali di tablet miring); lebih dari satu bisa digeser dan kartu berikutnya mengintip. */
@Composable
internal fun ResumeRow(items: List<KomikHistItem>, onOpen: (KomikHistItem) -> Unit, onRead: (KomikHistItem) -> Unit) {
    if (items.size == 1) { ResumeCard(items[0], if (com.ninonime.app.ui.screens.isWideWindow()) Modifier.width(460.dp) else Modifier.fillMaxWidth(), { onOpen(items[0]) }) { onRead(items[0]) }; return }
    val list = rememberLazyListState()
    val width = ((LocalConfiguration.current.screenWidthDp - 40) * .86f).coerceIn(250f, 350f).dp
    LazyRow(Modifier.edgeToEdge(20.dp), list, PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), flingBehavior = rememberSnapFlingBehavior(list)) {
        items(items, key = { it.src + "|" + it.id }) { h -> ResumeCard(h, Modifier.width(width), { onOpen(h) }) { onRead(h) } }
    }
}

/** Sampul (ketuk = info komik), judul, chapter dan halaman, chapter baru atau waktu baca, lalu kemajuan di chapter itu. */
@Composable
private fun ResumeCard(h: KomikHistItem, modifier: Modifier, onOpen: () -> Unit, onRead: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val latest = KomikLibrary.latest[KomikLibrary.key(h.src, h.id)]?.ch
    val fresh = remember(h, latest) { newChapters(latest, h.chapter) }
    Row(
        modifier.clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable(onClick = onRead).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ComicImage(h.src, h.id, h.cover, h.title, Modifier.size(width = 72.dp, height = 108.dp).bookCover(h.src, h.id, 10.dp) { m -> ComicImage(h.src, h.id, h.cover, h.title, m, crop = true) }.clip(RoundedCornerShape(10.dp)).background(Nn.S2).clickable(onClickLabel = "Info komik", onClick = onOpen))
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(h.title, color = Nn.Tx, fontSize = 14.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("Chapter ${h.chapter} · halaman ${h.page}", color = Nn.Soft, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (fresh > 0) "$fresh chapter baru" else listOf(srcName(h.src), KomikTime.ago(h.readAt, System.currentTimeMillis())).filter { it.isNotEmpty() }.joinToString(" · "),
                color = if (fresh > 0) Nn.Gold else Nn.Mu, fontSize = 11.5.sp, fontWeight = if (fresh > 0) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            // posisi halaman dalam chapter (jumlah halaman dicatat di HP saat membaca); belum tercatat → bilah kecil seperti Ninokuu
            ProgressBar(KomikReader.pageFrac(h.src, h.id, h.chapter, h.page) ?: 0.04f, Nn.Red, Modifier.padding(top = 5.dp))
        }
        Box(Modifier.size(40.dp).clip(CircleShape).background(Nn.Red), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("play", 2f), "Lanjut baca", tint = Color.White, modifier = Modifier.size(17.dp))
        }
    }
}
