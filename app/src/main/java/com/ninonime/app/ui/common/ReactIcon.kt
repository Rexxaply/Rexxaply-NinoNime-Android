package com.ninonime.app.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Jenis gerak ikon reaksi. */
enum class ReactKind { HEART, BELL, LIKE }

/**
 * Ikon tombol Simpan / Notifikasi / Like dengan animasi saat dinyalakan:
 *  - HEART: membesar memantul + percikan titik melingkar
 *  - BELL: lonceng berayun (peluruh) + riak lingkaran
 *  - LIKE: jempol miring naik memantul + percikan
 * Saat dimatikan: mengecil sebentar lalu kembali (tanpa percikan). Warna ikut beranimasi.
 * Tidak beranimasi pada komposisi pertama (hanya saat nilainya benar-benar berubah).
 */
@Composable
fun ReactIcon(kind: ReactKind, on: Boolean, vector: ImageVector, desc: String?, onTint: Color, offTint: Color, size: Dp) {
    val tint by animateColorAsState(if (on) onTint else offTint, tween(220), label = "reactTint")
    val scale = remember { Animatable(1f) }
    val rot = remember { Animatable(0f) }
    val burst = remember { Animatable(1f) } // 0..1 sedang jalan, 1 = selesai (tidak digambar)
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(on) {
        if (first) { first = false; return@LaunchedEffect }
        if (on) {
            launch { burst.snapTo(0f); burst.animateTo(1f, tween(560, easing = FastOutSlowInEasing)) }
            when (kind) {
                ReactKind.HEART -> { scale.snapTo(0.55f); scale.animateTo(1f, spring(0.35f, Spring.StiffnessMedium)) }
                ReactKind.LIKE -> {
                    launch { rot.snapTo(-32f); rot.animateTo(0f, spring(0.4f, Spring.StiffnessMedium)) }
                    scale.snapTo(0.6f); scale.animateTo(1f, spring(0.35f, Spring.StiffnessMedium))
                }
                ReactKind.BELL -> {
                    launch { scale.snapTo(1.15f); scale.animateTo(1f, spring(0.5f, Spring.StiffnessLow)) }
                    for (a in floatArrayOf(24f, -20f, 14f, -9f, 4f, 0f)) rot.animateTo(a, tween(95))
                }
            }
        } else {
            rot.snapTo(0f)
            scale.animateTo(0.78f, tween(80)); scale.animateTo(1f, spring(0.5f, Spring.StiffnessMedium))
        }
    }
    Box(
        Modifier.size(size).graphicsLayer { clip = false },
        contentAlignment = Alignment.Center,
    ) {
        if (burst.value < 1f) Canvas(Modifier.size(size).graphicsLayer { clip = false }) {
            val t = burst.value
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            val r = this.size.minDimension / 2f
            val fade = (1f - t).coerceIn(0f, 1f)
            if (kind == ReactKind.BELL) {
                // riak lingkaran yang membesar lalu pudar
                drawCircle(onTint.copy(alpha = 0.55f * fade), radius = r * (0.7f + 1.0f * t), center = c, style = Stroke(width = (2.2f * (1f - t) + 0.5f) * density))
            } else {
                val n = 7
                for (i in 0 until n) {
                    val ang = Math.toRadians(i * 360.0 / n - 90.0)
                    val dist = r * (0.85f + 0.95f * t)
                    val p = Offset(c.x + (Math.cos(ang) * dist).toFloat(), c.y + (Math.sin(ang) * dist).toFloat())
                    drawCircle(onTint.copy(alpha = 0.9f * fade), radius = (2.4f * (1f - t * 0.6f)) * density, center = p)
                }
            }
        }
        Icon(
            vector, desc, tint = tint,
            modifier = Modifier.size(size).graphicsLayer {
                scaleX = scale.value; scaleY = scale.value; rotationZ = rot.value
                transformOrigin = if (kind == ReactKind.BELL) TransformOrigin(0.5f, 0.12f) else TransformOrigin.Center
            },
        )
    }
}
