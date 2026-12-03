package com.ninonime.app.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Batas geser mini-player (px, relatif terhadap posisi bawaan di kanan-bawah) + lebarnya. */
internal data class MiniBounds(val minDx: Float, val maxDx: Float, val minDy: Float, val maxDy: Float, val w: Float)

/**
 * Seret turun dari video / judul = halaman pemutar mengecil mengikuti jari menjadi mini-player (seperti YouTube).
 * [prog] 0 = halaman penuh, 1 = mini. Dilepas: lewat ±30% atau lemparan ke bawah → [onMinimize]; kurang dari itu → kembali.
 * Hanya sentuhan yang dimulai di [startArea] yang dipakai, supaya daftar episode / komentar tetap bisa digulir.
 */
internal fun Modifier.pullToMinimize(
    startArea: (Offset) -> Boolean, travelPx: Float, prog: Animatable<Float, AnimationVector1D>, scope: CoroutineScope, onMinimize: () -> Unit,
): Modifier = pointerInput(travelPx) {
    var ok = false; var total = 0f
    val vt = VelocityTracker()
    val back = { scope.launch { prog.animateTo(0f, spring(1f, Spring.StiffnessMediumLow)) }; Unit }
    detectVerticalDragGestures(
        onDragStart = { o -> ok = startArea(o); total = 0f; vt.resetTracking(); if (ok) scope.launch { prog.stop() } },
        onVerticalDrag = { c, dy ->
            if (!ok) return@detectVerticalDragGestures
            c.consume()
            total = (total + dy).coerceAtLeast(0f)
            vt.addPosition(c.uptimeMillis, Offset(0f, total))
            scope.launch { prog.snapTo((total / travelPx).coerceIn(0f, 1f)) }
        },
        onDragEnd = {
            if (!ok) return@detectVerticalDragGestures
            val v = vt.calculateVelocity().y
            if (prog.value > 0.3f || v > 900f) onMinimize() else back()
        },
        onDragCancel = { if (ok) back() },
    )
}

/**
 * Geser mini-player bebas ke mana saja; dilepas → menempel ke sisi terdekat. Diseret lewat tepi layar (atau dilempar ke samping)
 * → [onDock] (menyelip ke samping, tersisa gagang). Dilempar cepat ke atas → [onExpand] (buka halaman pemutar).
 */
internal fun Modifier.miniDrag(
    b: MiniBounds, dxA: Animatable<Float, AnimationVector1D>, dyA: Animatable<Float, AnimationVector1D>, scope: CoroutineScope,
    onDock: (Int) -> Unit, onExpand: () -> Unit,
): Modifier = pointerInput(b) {
    val vt = VelocityTracker()
    var px = 0f; var py = 0f; var tx = 0f; var ty = 0f
    val over = b.w * 0.7f
    detectDragGestures(
        onDragStart = { px = dxA.value; py = dyA.value; tx = 0f; ty = 0f; vt.resetTracking(); scope.launch { dxA.stop(); dyA.stop() } },
        onDrag = { c, d ->
            c.consume()
            px = (px + d.x).coerceIn(b.minDx - over, b.maxDx + over); py = (py + d.y).coerceIn(b.minDy, b.maxDy)
            tx += d.x; ty += d.y; vt.addPosition(c.uptimeMillis, Offset(tx, ty))
            scope.launch { dxA.snapTo(px); dyA.snapTo(py) }
        },
        onDragEnd = {
            val v = vt.calculateVelocity()
            val mid = (b.minDx + b.maxDx) / 2f
            when {
                v.y < -1800f && abs(v.y) > abs(v.x) * 1.2f -> onExpand()
                px > b.maxDx + b.w * 0.3f || (v.x > 1500f && px > mid) -> onDock(1)
                px < b.minDx - b.w * 0.3f || (v.x < -1500f && px < mid) -> onDock(-1)
                else -> scope.launch { dxA.animateTo(if (px > mid) b.maxDx else b.minDx, spring(0.8f, Spring.StiffnessMedium)) }
            }
        },
    )
}
