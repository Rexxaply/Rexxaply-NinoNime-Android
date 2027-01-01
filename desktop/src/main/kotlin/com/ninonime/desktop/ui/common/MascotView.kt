package com.ninonime.desktop.ui.common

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
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Mascot
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.theme.Art

@Composable
internal fun MascotArt(m: Mascot, modifier: Modifier = Modifier) = Image(Art.mascot(m), null, modifier, filterQuality = FilterQuality.High)

/** Maskot yang muncul membesar sekali, lalu mengayun pelan. Diam bila animasi dekorasi dimatikan. */
@Composable
internal fun MascotLive(m: Mascot, size: Dp, modifier: Modifier = Modifier) {
    val pop = remember { Animatable(if (Looks.moving) 0f else 1f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = .6f, stiffness = Spring.StiffnessLow)) }
    val bob = if (Looks.moving) rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse)) else null
    MascotArt(m, modifier.size(size).graphicsLayer {
        val k = pop.value; val b = bob?.value ?: 0f
        scaleX = .7f + .3f * k; scaleY = scaleX; alpha = k.coerceIn(0f, 1f); translationY = -4.dp.toPx() * b; rotationZ = (b - .5f) * 2.4f
    })
}
