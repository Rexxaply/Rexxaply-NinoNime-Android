package com.ninonime.app.ui.komik

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.screens.isWideWindow
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/** Ruang kosong di kiri dan kanan kolom komik mode Scroll. Di tablet miring gambarnya tidak dibiarkan selebar layar supaya tetap nyaman dibaca; selain itu 0. */
@Composable
internal fun readerSide(): Dp {
    if (!isWideWindow()) return 0.dp
    val w = LocalConfiguration.current.screenWidthDp
    return ((w - minOf(w * .58f, 720f)) / 2).dp
}

/** Judul dan chapter di bilah atas pembaca; ketuk = daftar chapter. Di tablet miring lebarnya cukup untuk ruang di samping komik. */
@Composable
internal fun RowScope.ReaderTitle(title: String, label: String, onClick: () -> Unit) {
    val side = readerSide()
    Column(
        (if (side > 0.dp) Modifier.width((side - 84.dp).coerceIn(150.dp, 280.dp)) else Modifier.weight(1f)).height(46.dp)
            .liquidGlass(RoundedCornerShape(22.dp), Color(0xFF2C2F36), alpha = 0.92f).clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title.ifBlank { "Memuat…" }, color = Nn.Tx, fontSize = 13.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (label.isNotBlank()) "Chapter $label" else "Chapter", color = Color(0xFFB5B9C4), fontSize = 11.5.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(NnIcons.get("down", 2.2f), null, tint = Color(0xFFB5B9C4), modifier = Modifier.padding(start = 3.dp).size(13.dp))
        }
    }
    if (side > 0.dp) Spacer(Modifier.weight(1f))
}

/**
 * Bilah bawah mode Scroll: posisi halaman, chapter sebelumnya, lanjut, suka, berikutnya. Di tablet miring semuanya satu baris supaya tidak menutupi
 * gambar. [nextCh] null = chapter terakhir; [like] null = chapter ini tidak bisa disukai; [comments] null = chapter ini tidak punya komentar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReaderDock(page: Int, total: Int, hasPrev: Boolean, nextCh: String?, onSeek: (Int) -> Unit, onPrev: () -> Unit, onNext: () -> Unit, onHome: () -> Unit, like: (@Composable () -> Unit)?, comments: (@Composable () -> Unit)? = null) {
    val wide = isWideWindow()
    val seek: @Composable (Modifier) -> Unit = { m ->
        Row(
            m.liquidGlass(RoundedCornerShape(22.dp), Color(0xFF0B1018), alpha = 0.82f).border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(22.dp)).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("$page / $total", color = Nn.Tx, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            SeekTrack(page, total, onSeek, Modifier.weight(1f))
        }
    }
    val next: @Composable (Modifier) -> Unit = { m ->
        val on = nextCh != null
        Row(
            m.height(48.dp).then(if (on) Modifier.clip(RoundedCornerShape(24.dp)).background(Nn.Red) else Modifier.liquidGlass(RoundedCornerShape(24.dp))).clickable(enabled = on, onClick = onNext),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            val c = if (on) Color.White else Nn.Mu
            Icon(KomikIcons.get(if (on) KomikIcons.READ else "check", 2f), null, tint = c, modifier = Modifier.size(if (on) 18.dp else 16.dp))
            Text(if (on) "  Lanjut Ch. $nextCh" else "  Chapter terakhir", color = c, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    val prev: @Composable () -> Unit = { GlassRound("back", "Chapter sebelumnya", enabled = hasPrev, size = 48, onClick = onPrev) }
    val last: @Composable () -> Unit = { GlassRound(if (nextCh != null) "chev" else "home", if (nextCh != null) "Chapter berikutnya" else "Kembali", size = 48) { if (nextCh != null) onNext() else onHome() } }
    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        val room = Modifier.windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility).padding(start = 12.dp, end = 12.dp, top = 26.dp, bottom = 16.dp)
        if (wide) Row(room.widthIn(max = 860.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            prev(); seek(Modifier.weight(1f)); comments?.invoke(); like?.invoke(); next(Modifier.width(176.dp)); last()
        } else Column(room.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { seek(Modifier.weight(1f).heightIn(min = 44.dp)); comments?.invoke() }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { prev(); next(Modifier.weight(1f)); like?.invoke(); last() }
        }
    }
}
