package com.ninonime.app.ui.common

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Updater
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Pemberitahuan pembaruan: spanduk yang turun dari atas (seperti notifikasi) selagi aplikasi dipakai; tanpa perlu menutup aplikasi.
 * Diketuk = langsung ke halaman unduhan; diseret ke atas / lewat 9 detik = tertutup (badge di Tentang aplikasi tetap ada).
 * Rilis diperiksa tiap 5 menit selagi aplikasi terbuka.
 */
@Composable
fun UpdatePrompt() {
    LaunchedEffect(Unit) { while (true) { Updater.check(); delay(5 * 60_000L) } }
    val u = Updater.offer ?: return
    if (!Updater.ready || Updater.whatsNew != null) return          // tunggu animasi pembuka selesai (dan catatan versi ditutup)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val hide = with(LocalDensity.current) { 220.dp.toPx() }
    val y = remember(u.version) { Animatable(-1f) }          // -1 = di atas layar, 0 = terlihat
    val drag = remember(u.version) { Animatable(0f) }
    LaunchedEffect(u.version) { y.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 380f)); delay(9_000); y.animateTo(-1f, tween(260)); Updater.dismiss() }
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp).widthIn(max = 460.dp).fillMaxWidth()
            .graphicsLayer { translationY = y.value * hide + drag.value; alpha = (1f + y.value * 1.6f).coerceIn(0f, 1f) }
            .shadow(14.dp, shape).clip(shape).background(Color(0xF2171C27)).border(0.5.dp, Nn.Line, shape)
            .pointerInput(u.version) {
                detectVerticalDragGestures(
                    onVerticalDrag = { c, d -> c.consume(); scope.launch { drag.snapTo((drag.value + d).coerceAtMost(0f)) } },
                    onDragEnd = { scope.launch { if (drag.value < -50.dp.toPx()) { y.animateTo(-1f, tween(200)); Updater.dismiss() } else drag.animateTo(0f, spring(1f, 400f)) } },
                    onDragCancel = { scope.launch { drag.animateTo(0f) } },
                )
            }
            .clickable {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                Updater.dismiss()
            }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Nn.Red), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("refresh", 2.2f), null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text("Pembaruan tersedia · ${u.version}", color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${u.kind} · kamu memakai ${BuildConfig.VERSION_NAME} · ketuk untuk memperbarui", color = Nn.Mu, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
