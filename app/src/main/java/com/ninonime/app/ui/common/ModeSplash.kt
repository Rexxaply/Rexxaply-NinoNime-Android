package com.ninonime.app.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.R
import com.ninonime.app.data.AppMode
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.delay

/**
 * Splash peralihan mode (~0,8 dtk): logo tujuan + "Sedang beralih ke …". Mode berganti di tengah splash (layar sudah tertutup).
 * Hanya tampil bila [AppMode.switchingTo] tidak null (tidak pernah bila gerbang Mode Baca tertutup).
 */
@Composable
fun ModeSplash() {
    val to = AppMode.switchingTo ?: return
    val a = remember { Animatable(0f) }
    LaunchedEffect(to) {
        a.animateTo(1f, tween(220))
        AppMode.commit()
        delay(360)
        a.animateTo(0f, tween(220))
        AppMode.finish()
    }
    Column(
        Modifier.fillMaxSize().graphicsLayer { alpha = a.value }.background(Nn.Bg)
            // menelan ketukan selama splash
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Image(painterResource(if (to) R.drawable.nk_logo else R.drawable.nn_icon), contentDescription = null, modifier = Modifier.size(96.dp))
        Spacer(Modifier.height(18.dp))
        Text(if (to) "Sedang beralih ke Ninokuu…" else "Sedang beralih ke NinoNime…", color = Nn.Tx, fontSize = 15.sp)
    }
}
