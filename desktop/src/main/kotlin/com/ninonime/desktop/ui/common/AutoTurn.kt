package com.ninonime.desktop.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.delay

private const val TURN_MS = 7000L
private const val STEPS = 28

/** Giliran banner yang berganti sendiri. [fill] = bagian waktu yang sudah lewat, 0..1. */
@Stable
class AutoTurn(private val state: MutableIntState, private val count: Int) {
    private val turn get() = state.intValue
    val at: Int get() = turn.mod(count)
    var fill by mutableFloatStateOf(0f)
        internal set

    fun move(by: Int) { if (by != 0) { state.intValue += by; fill = 0f } }
    fun next() = move(1)
}

/** Berhenti selama jendelanya tidak dipakai, [paused] (kursor di atasnya), atau [away] (sudah tergulir lewat). */
@Composable
fun rememberAutoTurn(count: Int, paused: Boolean, away: () -> Boolean): AutoTurn {
    val state = rememberSaveable { mutableIntStateOf(0) }
    val auto = remember(count) { AutoTurn(state, count) }
    val active = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(auto, state.intValue, active, paused) {
        if (!active || paused || count < 2) return@LaunchedEffect
        // maju bertahap: garis setipis itu tidak perlu menggambar ulang seluruh jendela 60 kali per detik
        while (true) {
            delay(TURN_MS / STEPS)
            if (away()) continue
            if (auto.fill >= 1f) { auto.next(); break }
            auto.fill += 1f / STEPS
        }
    }
    return auto
}
