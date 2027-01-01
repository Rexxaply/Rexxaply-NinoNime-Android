package com.ninonime.app.ui.common

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.R
import com.ninonime.app.data.Mascot
import com.ninonime.app.data.MascotPick
import com.ninonime.app.ui.theme.Nn

@DrawableRes
private fun Mascot.art(): Int = when (this) {
    Mascot.WAVE -> R.drawable.maskot_wave
    Mascot.SLEEPY -> R.drawable.maskot_sleepy
    Mascot.READ -> R.drawable.maskot_read
    Mascot.MUSIC -> R.drawable.maskot_music
    Mascot.POPCORN -> R.drawable.maskot_popcorn
    Mascot.PARTY -> R.drawable.maskot_party
    Mascot.SEARCH -> R.drawable.maskot_search
    Mascot.EMPTY -> R.drawable.maskot_empty
    Mascot.OFFLINE -> R.drawable.maskot_offline
    Mascot.FIX -> R.drawable.maskot_fix
    Mascot.CONFUSED -> R.drawable.maskot_confused
    Mascot.PHONE -> R.drawable.maskot_phone
    Mascot.LOVE -> R.drawable.maskot_love
    Mascot.BIRTHDAY -> R.drawable.maskot_birthday
    Mascot.COIN -> R.drawable.maskot_coin
    Mascot.TROPHY -> R.drawable.maskot_trophy
    Mascot.CHEER -> R.drawable.maskot_cheer
    Mascot.POINT -> R.drawable.maskot_point
}

@Composable
fun MascotArt(m: Mascot, modifier: Modifier = Modifier) = Image(painterResource(m.art()), null, modifier)

/** Maskot yang muncul membesar sekali, lalu mengayun pelan. Diam bila animasi HP dimatikan. */
@Composable
fun MascotLive(m: Mascot, size: Dp, modifier: Modifier = Modifier) {
    val still = reduceMotion()
    val pop = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = .6f, stiffness = Spring.StiffnessLow)) }
    val bob = if (still) null else rememberInfiniteTransition(label = "maskot").animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "ayun")
    MascotArt(m, modifier.size(size).graphicsLayer {
        val k = pop.value; val b = bob?.value ?: 0f
        scaleX = .7f + .3f * k; scaleY = scaleX; alpha = k.coerceIn(0f, 1f); translationY = -4.dp.toPx() * b; rotationZ = (b - .5f) * 2.4f
    })
}

/** HP sedang tersambung ke internet. Hanya untuk memilih gambarnya. */
private fun online(ctx: Context): Boolean = runCatching {
    val cm = ctx.getSystemService(ConnectivityManager::class.java)
    cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
}.getOrDefault(true)

/**
 * Pesan kosong atau gagal dengan maskot. [icon] = jenis pesannya untuk memilih pose (`MascotPick.of`), [failed] = memang gagal dimuat.
 * Jangan dipakai di halaman 18+.
 */
@Composable
fun MascotNote(title: String, text: String = "", modifier: Modifier = Modifier, icon: String = "", failed: Boolean = false, size: Dp = 148.dp, action: String? = null, onAction: () -> Unit = {}) {
    val ctx = LocalContext.current
    val m = remember(title, text, icon, failed) { val on = online(ctx); if (failed) MascotPick.failed("$title $text", on) else MascotPick.of(icon, "$title $text", on) }
    Column(modifier.fillMaxWidth().padding(horizontal = 24.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        MascotLive(m, size, Modifier.padding(bottom = 8.dp))
        Text(title, color = Nn.Tx, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (text.isNotBlank()) Text(text, color = Nn.Mu, fontSize = 13.sp, lineHeight = 19.sp, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 360.dp))
        if (action != null) NnButton(action, onAction, Modifier.padding(top = 10.dp).widthIn(max = 220.dp), primary = false)
    }
}
