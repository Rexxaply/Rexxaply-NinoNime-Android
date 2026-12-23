package com.ninonime.desktop.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.ninonime.desktop.images.Tone
import com.ninonime.desktop.theme.Nn

/** Warna dari sampul [url], berganti perlahan. Selama belum siap memakai [fallback]. */
@Composable
fun rememberTint(url: String, fallback: Color = Nn.Red): State<Color> {
    val soft by rememberSoft(url)
    val tone = remember(soft) { soft?.let { Tone.of(it) } }
    return animateColorAsState(tone ?: fallback, tween(1100))
}
