package com.ninonime.app.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Updater
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.delay

private val Orange = Color(0xFFFF8A3D)

/** Catatan versi (gaya Ninokuu, sekeluarga dengan popup Login harian): tampil sekali setelah aplikasi diperbarui, tepat setelah animasi pembuka. */
@Composable
fun WhatsNewHost(ready: Boolean) {
    LaunchedEffect(Unit) { Updater.checkWhatsNew() }
    val u = Updater.whatsNew
    AnimatedVisibility(u != null && ready, enter = fadeIn(), exit = fadeOut()) { if (u != null) WhatsNewCard(u.notes) { Updater.closeWhatsNew() } }
}

@Composable
private fun WhatsNewCard(notes: List<String>, onClose: () -> Unit) {
    var enter by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { enter = true }
    val pop by animateFloatAsState(if (enter) 1f else .86f, spring(dampingRatio = .6f, stiffness = Spring.StiffnessMediumLow), label = "wnPop")
    val shape = RoundedCornerShape(30.dp)
    Box(
        Modifier.fillMaxSize().background(Color(0xB803050A)).clickable(remember { MutableInteractionSource() }, null, onClick = onClose)
            .statusBarsPadding().navigationBarsPadding().padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 460.dp).fillMaxWidth().graphicsLayer { scaleX = pop; scaleY = pop }
                .shadow(30.dp, shape).clip(shape)
                .background(Brush.linearGradient(listOf(Color(0xFF2A2420), Color(0xFF1A1C26), Color(0xFF2B1620))))
                .border(1.dp, Color.White.copy(alpha = .08f), shape)
                .clickable(remember { MutableInteractionSource() }, null) { }
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(72.dp).shadow(22.dp, RoundedCornerShape(22.dp), spotColor = Orange).clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(Nn.Gold, Orange))),
                contentAlignment = Alignment.Center,
            ) { Icon(NnIcons.get("sparkle", 2.2f), null, tint = Color(0xFF1A1200), modifier = Modifier.size(34.dp)) }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Yang baru di NinoNime", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, textAlign = TextAlign.Center)
                Text(
                    "v${BuildConfig.VERSION_NAME}", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF1A1200),
                    modifier = Modifier.clip(CircleShape).background(Brush.horizontalGradient(listOf(Nn.Gold, Orange))).padding(horizontal = 14.dp, vertical = 5.dp),
                )
            }
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                notes.forEachIndexed { i, n -> NoteRow(n, i) }
            }
            Box(
                Modifier.fillMaxWidth().clip(CircleShape).background(Nn.Red).clickable(onClick = onClose).padding(vertical = 15.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Mengerti", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White) }
        }
    }
}

/** Satu butir catatan; muncul bergantian dari bawah. Awalan "Judul:" ditebalkan berwarna emas. */
@Composable
private fun NoteRow(text: String, index: Int) {
    var go by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(160L + index * 90L); go = true }
    val a by animateFloatAsState(if (go) 1f else 0f, tween(320), label = "wnA")
    val shape = RoundedCornerShape(16.dp)
    val head = text.substringBefore(": ", "").takeIf { it.isNotEmpty() && it.length <= 28 && text.contains(": ") }
    val body = if (head != null) text.substringAfter(": ") else text
    Row(
        Modifier.fillMaxWidth().graphicsLayer { alpha = a; translationY = (1f - a) * 18f }.clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xFF2E2920), Color(0xFF241F24)))).border(1.dp, Color.White.copy(alpha = .06f), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.padding(top = 1.dp).size(22.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Nn.Gold, Orange))), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("check", 3f), null, tint = Color(0xFF1A1200), modifier = Modifier.size(13.dp))
        }
        Text(
            buildAnnotatedString {
                if (head != null) withStyle(SpanStyle(color = Nn.Gold, fontWeight = FontWeight.ExtraBold)) { append(head); append("  ") }
                append(body)
            },
            fontSize = 13.5.sp, lineHeight = 19.sp, color = Nn.Tx,
        )
    }
}
