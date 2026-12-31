package com.ninonime.app.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.AppUpdate
import com.ninonime.app.data.UpdateFile
import com.ninonime.app.data.UpdateInfo
import com.ninonime.app.data.UpdateNotice
import com.ninonime.app.data.Updater
import com.ninonime.app.data.download.Downloads
import com.ninonime.app.data.komik.KomikDownloads
import com.ninonime.app.ui.player.PlayerHost
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.delay

/** Versi yang sudah diberitahukan (di Beranda atau di pemutar); pemutar tidak mengulanginya selama aplikasi terbuka. */
private object Told { var version by mutableStateOf("") }

/** Pembaruan yang boleh diberitahukan saat ini, null = tidak ada. */
@Composable
private fun updateNow(): UpdateInfo? {
    val u = Updater.offer ?: return null
    val downloading = KomikDownloads.active != null || Downloads.jobs.any { it.state == Downloads.St.RUNNING || it.state == Downloads.St.QUEUED }
    return u.takeIf {
        UpdateNotice.open(
            settled = Updater.ready && Updater.whatsNew == null, offerable = AppUpdate.canOffer(u), asked = Updater.asked,
            installing = AppUpdate.target != null, downloading = downloading,
        )
    }
}

private fun install(u: UpdateInfo) { PlayerHost.holdForUpdate(); AppUpdate.start(u) }

private val inEase = CubicBezierEasing(.32f, .72f, 0f, 1f)
private val outEase = CubicBezierEasing(.4f, 0f, 1f, 1f)

/** Bilah pembaruan di Beranda: di bawah logo dan salam, lalu menempel di atas selama halamannya digulir. Tetap ada sampai dipasang atau "Nanti". */
@Composable
fun HomeUpdateBar(list: LazyListState, modifier: Modifier = Modifier) {
    val now = updateNow()
    var last by remember { mutableStateOf<UpdateInfo?>(null) }
    if (now != null) last = now
    // Beranda tetap tergambar di balik halaman pemutar; di sana bilahnya belum terlihat
    val seen = now != null && PlayerHost.mode != PlayerHost.Mode.FULL
    LaunchedEffect(seen, now?.version) { if (seen && now != null) { delay(1_000); Told.version = now.version } }
    val bar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    AnimatedVisibility(
        now != null,
        modifier.padding(top = bar).offset {
            IntOffset(0, UpdateNotice.top(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset, 74.dp.roundToPx() + 22.sp.roundToPx(), 10.dp.roundToPx()))
        },
        enter = slideInVertically(tween(420, easing = inEase)) { -it } + fadeIn(tween(260)),
        exit = slideOutVertically(tween(260, easing = outEase)) { -it } + fadeOut(tween(220)),
    ) {
        val u = now ?: last ?: return@AnimatedVisibility
        UpdateBar(u, onInstall = { if (now != null) install(now) }, onLater = { if (now != null) Updater.dismiss() }, Modifier.padding(horizontal = 12.dp))
    }
}

/**
 * Pemberitahuan yang sama di atas pemutar (tegak dan layar penuh). Videonya terus berjalan, dan pemberitahuannya menutup sendiri setelah
 * [UpdateNotice.PLAYER_MS]. "Nanti" di sini hanya menutup yang ini; yang di Beranda tetap ada.
 */
@Composable
fun PlayerUpdateBar() {
    if (PlayerHost.inPip) return
    val now = updateNow()
    val inPlayer = PlayerHost.mode == PlayerHost.Mode.FULL && !PlayerHost.locked
    var shown by remember { mutableStateOf<UpdateInfo?>(null) }
    var last by remember { mutableStateOf<UpdateInfo?>(null) }
    val go = UpdateNotice.startInPlayer(now != null, inPlayer, PlayerHost.busyBlocking, now?.version.orEmpty(), Told.version)
    LaunchedEffect(go) { if (go && now != null) { last = now; shown = now; Told.version = now.version } }
    val stay = now != null && inPlayer
    LaunchedEffect(stay) { if (!stay) shown = null }
    val left = remember { Animatable(1f) }
    LaunchedEffect(shown) {
        if (shown == null) return@LaunchedEffect
        left.snapTo(1f)
        left.animateTo(0f, tween(UpdateNotice.PLAYER_MS.toInt(), easing = LinearEasing))
        shown = null
    }
    // layar penuh: bilah status datang dan pergi bersama kendali pemutar, jadi yang diikuti hanya lubang kameranya
    val top = (if (PlayerHost.fullscreen) WindowInsets.displayCutout else WindowInsets.statusBars).asPaddingValues().calculateTopPadding()
    Box(Modifier.fillMaxSize().padding(top = top + 10.dp, start = 12.dp, end = 12.dp), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(
            shown != null,
            enter = slideInVertically(tween(420, easing = inEase)) { -it * 3 / 2 } + fadeIn(tween(260)),
            exit = slideOutVertically(tween(260, easing = outEase)) { -it * 3 / 2 } + fadeOut(tween(240)),
        ) {
            val u = shown ?: last ?: return@AnimatedVisibility
            UpdateBar(u, onInstall = { if (shown != null) { shown = null; install(u) } }, onLater = { shown = null }, left = { left.value })
        }
    }
}

/** Bilah ringkas gaya spanduk pembaruan Ninokuu. [left] = sisa waktu 1..0, digambar sebagai garis tipis di tepi bawah; null = tanpa batas waktu. */
@Composable
private fun UpdateBar(u: UpdateInfo, onInstall: () -> Unit, onLater: () -> Unit, modifier: Modifier = Modifier, left: (() -> Float)? = null) {
    val shape = RoundedCornerShape(22.dp)
    val size = if (AppUpdate.ready(u)) "" else UpdateFile.sizeText(AppUpdate.load(u))
    Row(
        modifier.widthIn(max = 420.dp).fillMaxWidth().shadow(14.dp, shape).clip(shape).background(Color(0xF71A2230)).border(1.dp, Color.White.copy(alpha = .14f), shape)
            .clickable(remember { MutableInteractionSource() }, null) {}      // sentuhan di sela tombol tidak menembus ke banner atau video
            .drawWithContent {
                drawContent()
                if (left != null) drawRect(Nn.Red, Offset(0f, this.size.height - 2.dp.toPx()), Size(this.size.width * left(), 2.dp.toPx()))
            }
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            buildAnnotatedString {
                append("Update baru tersedia ")
                withStyle(SpanStyle(color = Nn.Mu, fontWeight = FontWeight.Medium)) { append("(${UpdateNotice.name(u.version)})"); if (size.isNotEmpty()) append(" · $size") }
            },
            color = Nn.Tx, fontSize = 13.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 4.dp),
        )
        Pill("Pasang", Nn.Red, Color.White, onInstall)
        Pill("Nanti", Color.White.copy(alpha = .08f), Nn.Soft, onLater)
    }
}

@Composable
private fun Pill(text: String, bg: Color, fg: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(Modifier.nnPress(onClick).heightIn(min = 40.dp).clip(shape).background(bg).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        Text(text, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
