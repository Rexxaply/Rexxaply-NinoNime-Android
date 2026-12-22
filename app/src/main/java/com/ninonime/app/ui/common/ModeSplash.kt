package com.ninonime.app.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.R
import com.ninonime.app.data.AppMode
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val EASE = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
private val RED = Color(0xFFE0242B)
private val GOLD = Color(0xFFF2B33D)

/**
 * Splash peralihan mode (±0,95 dtk): latar gelap memudar masuk dengan cahaya radial merah-emas, logo tujuan muncul dengan pegas
 * lembut + denyut cahaya di belakangnya, teks "Beralih ke …" memudar sambil naik, lalu garis kemajuan berkilau.
 * Mode berganti di tengah splash (layar sudah tertutup). Tidak pernah tampil bila gerbang Mode Baca tertutup.
 */
@Composable
fun ModeSplash() {
    val to = AppMode.switchingTo ?: return
    val bg = remember { Animatable(0f) }        // latar (masuk & keluar)
    val logo = remember { Animatable(0f) }      // skala/opasitas logo
    val txt = remember { Animatable(0f) }       // teks naik
    val bar = remember { Animatable(0f) }       // kemajuan
    LaunchedEffect(to) {
        coroutineScope {
            launch { logo.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)) }
            launch { delay(120); txt.animateTo(1f, tween(320, easing = EASE)) }
            launch { delay(80); bar.animateTo(1f, tween(720, easing = FastOutSlowInEasing)) }
            bg.animateTo(1f, tween(220, easing = LinearEasing))
            AppMode.commit()
            delay(500)
        }
        bg.animateTo(0f, tween(240, easing = EASE))
        AppMode.finish()
    }
    val inf = rememberInfiniteTransition(label = "splash")
    val pulse by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
    val shine by inf.animateFloat(-0.4f, 1.4f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "shine")
    val accent = if (to) RED else GOLD
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = bg.value }.background(Nn.Bg)
            .drawBehind {
                // cahaya radial lembut sesuai identitas tujuan
                val c = Offset(size.width / 2f, size.height * 0.44f)
                drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = .22f), GOLD.copy(alpha = .06f), Color.Transparent), c, size.minDimension * 0.75f), size.minDimension * 0.75f, c)
            }
            // menelan ketukan selama splash
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                // denyut cahaya di belakang logo
                Box(
                    Modifier.size(170.dp).graphicsLayer { val k = 0.9f + 0.12f * pulse; scaleX = k; scaleY = k; alpha = logo.value.coerceIn(0f, 1f) * (0.55f + 0.45f * pulse) }
                        .background(Brush.radialGradient(listOf(accent.copy(alpha = .45f), GOLD.copy(alpha = .12f), Color.Transparent))),
                )
                Image(
                    painterResource(if (to) R.drawable.nk_logo else R.drawable.nn_icon), contentDescription = null,
                    modifier = Modifier.size(104.dp).graphicsLayer {
                        val k = 0.6f + 0.4f * logo.value; scaleX = k; scaleY = k; alpha = logo.value.coerceIn(0f, 1f)
                    }.clip(RoundedCornerShape(26.dp)),
                )
            }
            Spacer(Modifier.height(22.dp))
            Text(
                buildAnnotatedString {
                    append("Beralih ke ")
                    withStyle(SpanStyle(color = accent, fontWeight = FontWeight.ExtraBold)) { append(if (to) "Ninokuu" else "NinoNime") }
                },
                color = Nn.Tx, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.graphicsLayer { alpha = txt.value; translationY = (1f - txt.value) * 14.dp.toPx() },
            )
            Spacer(Modifier.height(16.dp))
            // garis kemajuan tipis dengan kilau berjalan
            Box(Modifier.width(120.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x1FFFFFFF)).graphicsLayer { alpha = txt.value }) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer { scaleX = bar.value; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }
                        .drawBehind {
                            drawRect(Brush.horizontalGradient(listOf(RED, GOLD)))
                            val x = size.width * shine
                            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .7f), Color.Transparent), startX = x - 30f, endX = x + 30f))
                        },
                )
            }
        }
    }
}
