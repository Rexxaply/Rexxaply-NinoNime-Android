package com.ninonime.app.ui.common

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.UpdateInfo
import com.ninonime.app.data.Updater
import com.ninonime.app.ui.theme.Nn

/** Jendela "Pembaruan tersedia" dengan gaya yang sama seperti versi web (js/update.js + .ask). */
@Composable
fun UpdatePrompt() {
    LaunchedEffect(Unit) { while (true) { Updater.check(); kotlinx.coroutines.delay(15 * 60_000L) } }
    val u = Updater.offer ?: return
    val ctx = LocalContext.current
    // masuk: meluncur dari bawah sambil memudar (jendela dibuat selebar layar supaya gerakannya tidak terpotong)
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    Dialog(onDismissRequest = { Updater.dismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { Updater.dismiss() },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedVisibility(
                visibleState = shown,
                enter = fadeIn(tween(240)) + slideInVertically(tween(340, easing = FastOutSlowInEasing)) { it / 4 },
            ) {
                UpdateCard(u, onLater = { Updater.dismiss() }, onUpdate = {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    Updater.dismiss()
                })
            }
        }
    }
}

@Composable
private fun UpdateCard(u: UpdateInfo, onLater: () -> Unit, onUpdate: () -> Unit) {
    Column(
        Modifier.padding(horizontal = 20.dp).widthIn(max = 360.dp).fillMaxWidth()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }   // ketukan di kartu tidak menutup
            .clip(RoundedCornerShape(24.dp)).background(Color(0xF011151D)).border(0.5.dp, Nn.Line, RoundedCornerShape(24.dp))
            .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 14.dp),
    ) {
        Text("Pembaruan tersedia", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, modifier = Modifier.padding(horizontal = 4.dp))
        Spacer(Modifier.height(10.dp))
        Box(Modifier.padding(horizontal = 4.dp).clip(CircleShape).background(Color(0x29E50914)).padding(horizontal = 10.dp, vertical = 3.dp)) {
            Text(u.kind, color = Nn.RedT, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            buildAnnotatedString {
                append("Versi ")
                withStyle(SpanStyle(color = Nn.Tx, fontWeight = FontWeight.Bold)) { append(u.version) }
                append(" · kamu memakai ${BuildConfig.VERSION_NAME}")
            },
            color = Nn.Soft, fontSize = 14.sp, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp),
        )
        if (u.notes.isNotEmpty()) {
            Column(
                Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = .05f)).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Yang baru", color = Nn.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                for (n in u.notes) Row(verticalAlignment = Alignment.Top) {
                    Box(Modifier.padding(start = 2.dp, top = 8.dp, end = 7.dp).size(5.dp).clip(CircleShape).background(Nn.Gold))
                    Text(n, color = Nn.Tx, fontSize = 13.5.sp, lineHeight = 19.sp)
                }
            }
        }
        Text(
            "Unduh lalu pasang menimpa aplikasi ini. Login, favorit, dan riwayat tetap aman.",
            color = Nn.Mu, fontSize = 12.5.sp, lineHeight = 18.sp, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp),
        )
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            AskBtn("Nanti", Color.White.copy(alpha = .07f), Nn.Tx, onLater)
            AskBtn("Perbarui sekarang", Nn.Red, Color.White, onUpdate)
        }
    }
}

@Composable
private fun AskBtn(label: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Box(
        Modifier.height(44.dp).widthIn(min = 84.dp).clip(RoundedCornerShape(14.dp)).background(bg).clickable(onClick = onClick).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = fg, fontSize = 14.5.sp, fontWeight = FontWeight.Bold) }
}
