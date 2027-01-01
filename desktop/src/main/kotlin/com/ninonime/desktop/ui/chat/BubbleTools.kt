package com.ninonime.desktop.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.ChatMsg
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.MenuLine
import com.ninonime.desktop.ui.common.MenuSpot
import com.ninonime.desktop.ui.common.RiseMenu
import com.ninonime.desktop.ui.common.hovered
import kotlinx.coroutines.delay

/** Yang bisa dilakukan pada satu pesan, untuk menu ⋯ dan klik kanan. */
internal fun BubbleEvents.lines(m: ChatMsg): List<MenuLine> = listOfNotNull(
    MenuLine("reply", "Balas") { reply(m) },
    if (m.text.isNotBlank() || m.share != null) MenuLine("copy", "Salin teks") { copy(m) } else null,
    if (m.mine) MenuLine("trash", "Hapus", danger = true) { delete(m) } else null,
)

/** Tombol ⋯ yang naik dari bawah saat pesannya didekati ([show]). Menunya terbuka begitu ⋯ ditunjuk atau diklik. [end] = menunya rata kanan. */
@Composable
internal fun BubbleDots(show: Boolean, end: Boolean, lines: List<MenuLine>, modifier: Modifier) {
    val dots = remember { MutableInteractionSource() }; val menu = remember { MutableInteractionSource() }
    var open by remember { mutableStateOf(false) }
    // dibaca dulu keduanya: bila digabung langsung dengan ||, menunya belum dipantau saat tetikus masuk ke sana
    val onDots = dots.hovered(); val onMenu = menu.hovered(); val near = onDots || onMenu
    // jeda pendek: lewat sekilas tidak membuka menu, dan menyeberang dari ⋯ ke menunya tidak menutupnya
    LaunchedEffect(near) { if (near) { delay(120); open = true } else { delay(260); open = false } }
    AnimatedVisibility(
        show || open, modifier, enter = slideInVertically(spring(dampingRatio = .7f, stiffness = 700f)) { it * 2 / 3 } + fadeIn(tween(120)), exit = slideOutVertically(tween(130)) { it / 2 } + fadeOut(tween(110)),
    ) {
        Box(Modifier.hoverable(dots)) {
            IconBtn("dots", "Pilihan pesan", Modifier.background(Nn.S2, CircleShape).border(1.dp, Nn.Line, CircleShape), Nn.Soft, DOTS.dp) { open = true }
            if (open) RiseMenu(lines, MenuSpot(end), { open = false }, source = menu)
        }
    }
}

/** Letak ⋯ di baris pesannya; [end] = menunya rata kanan. */
internal data class DotsSpot(val at: IntOffset, val end: Boolean)

/** Di samping balon, di tengah tingginya. Bila balonnya selebar panel: di pojok kiri bawahnya, sebaris dengan jam, karena di situ tidak pernah ada tulisan. Dalam px. */
internal fun dotsAt(bubble: IntRect, width: Int, mine: Boolean, size: Int, gap: Int): DotsSpot {
    val room = size + gap; val y = bubble.top + (bubble.height - size) / 2
    return when {
        mine && bubble.left >= room -> DotsSpot(IntOffset(bubble.left - room, y), false)
        !mine && width - bubble.right >= room -> DotsSpot(IntOffset(bubble.right + gap, y), true)
        else -> DotsSpot(IntOffset(bubble.left + gap, bubble.bottom - size), false)
    }
}

internal const val DOTS = 32
