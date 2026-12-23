package com.ninonime.desktop.ui.common

import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Digenggam lalu digeser dengan tetikus. Gerakan kecil tetap dianggap klik; begitu melewati ambang, klik pada kartu di bawahnya batal.
 * [onMove] menerima geseran mendatar (px), [onEnd] kecepatannya saat dilepas (px per detik).
 */
fun Modifier.grabX(key: Any?, onStart: () -> Unit = {}, onMove: (Float) -> Unit, onEnd: (Float) -> Unit) = pointerInput(key) {
    val slop = 6.dp.toPx()
    awaitPointerEventScope {
        while (true) {
            val down = awaitPointerEvent(PointerEventPass.Initial)
            if (down.type != PointerEventType.Press || !down.buttons.isPrimaryPressed) continue
            val from = down.changes.first().position
            val speed = VelocityTracker()
            var last = from
            var held = false
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                val c = e.changes.first()
                speed.addPosition(c.uptimeMillis, c.position)
                if (!c.pressed) {
                    if (held) { c.consume(); onEnd(speed.calculateVelocity().x) }
                    break
                }
                val far: Offset = c.position - from
                if (!held && abs(far.x) > slop && abs(far.x) > abs(far.y)) { held = true; last = c.position; onStart() }
                if (held) { onMove(c.position.x - last.x); last = c.position; c.consume() }
            }
        }
    }
}

/** Geser, lempar, dan berhenti tepat di tepi kartu, jadi tidak ada sampul yang tertinggal separuh. [step] = lebar satu kartu dan jaraknya (px). */
class RowGlide(private val list: LazyListState, private val scope: CoroutineScope, private val step: () -> Float) {
    private var job: Job? = null
    private val at get() = list.firstVisibleItemIndex * step() + list.firstVisibleItemScrollOffset

    fun hold() { job?.cancel() }
    fun move(dx: Float) { list.dispatchRawDelta(-dx) }
    fun release(speed: Float) = glide(settle(at, speed, step(), list.layoutInfo.totalItemsCount))
    /** Tombol panah: maju atau mundur [cards] kartu. */
    fun jump(cards: Int) = glide(settle(at + cards * step(), 0f, step(), list.layoutInfo.totalItemsCount))

    private fun glide(to: Float) {
        job?.cancel()
        job = scope.launch { list.animateScrollBy(to - at, spring(dampingRatio = 1f, stiffness = 110f)) }
    }
}

/** Titik berhenti setelah dilepas: terbawa sesuai kecepatannya, lalu dibulatkan ke kartu terdekat. */
internal fun settle(at: Float, speed: Float, step: Float, total: Int): Float {
    if (step <= 0f) return at
    val flick = if (abs(speed) > 350f) -speed * .28f else 0f
    var card = Math.round((at + flick) / step)
    val now = Math.round(at / step)
    // sentilan cepat tapi pendek tetap berpindah paling sedikit satu kartu
    if (flick != 0f && card == now) card = if (flick > 0) kotlin.math.floor(at / step).toInt() + 1 else kotlin.math.ceil(at / step).toInt() - 1
    return card.coerceIn(0, maxOf(0, total - 1)) * step
}
