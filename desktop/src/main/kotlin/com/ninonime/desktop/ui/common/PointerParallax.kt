package com.ninonime.desktop.ui.common

import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput

/** Letak kursor di atas satu bidang (banner, latar masuk), -1..1 dari tengahnya, dihaluskan dengan pegas. */
@Stable
class PointerParallax {
    internal var goal by mutableStateOf(Offset.Zero)
    var inside by mutableStateOf(false)
        internal set
    internal lateinit var smooth: State<Offset>
    /** Dibaca di dalam graphicsLayer supaya hanya digambar ulang, tidak disusun ulang. */
    val now: Offset get() = smooth.value
}

@Composable
fun rememberPointerParallax(): PointerParallax {
    val p = remember { PointerParallax() }
    p.smooth = animateOffsetAsState(p.goal, spring(stiffness = 60f))
    return p
}

fun Modifier.trackPointer(p: PointerParallax) = pointerInput(p) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent()
            p.inside = e.type != PointerEventType.Exit
            val at = e.changes.first().position
            p.goal = if (!p.inside || size.width == 0) Offset.Zero
            else Offset((at.x / size.width * 2 - 1).coerceIn(-1f, 1f), (at.y / size.height * 2 - 1).coerceIn(-1f, 1f))
        }
    }
}
