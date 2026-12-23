package com.ninonime.desktop.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.komik.ComicTab
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Pencarian di bilah atas: hanya kaca pembesar, lalu memanjang dan memperlihatkan pintasannya saat didekati. Kolomnya sendiri ada di halaman Cari. */
@Composable
fun SearchOrb() {
    val nav = LocalNavigator.current
    val searching = nav.current == Route.Search || nav.current == Route.Comics && Comics.tab == ComicTab.FIND
    AnimatedVisibility(!searching, enter = fadeIn() + scaleIn(spring(dampingRatio = .55f, stiffness = 420f), .4f), exit = fadeOut() + scaleOut(targetScale = .4f)) {
        val src = remember { MutableInteractionSource() }
        val over = src.hovered()
        val wide by animateFloatAsState(if (over) 1f else 0f, spring(dampingRatio = .74f, stiffness = 420f))
        val lens by animateFloatAsState(if (over) 1f else 0f, spring(dampingRatio = .32f, stiffness = 260f))
        Row(
            Modifier.height(36.dp).width((36 + 118 * wide).coerceAtLeast(36f).dp).semantics { contentDescription = "Cari judul" }.press(src, CircleShape) { nav.search() }.background(Nn.S2.copy(alpha = (.35f + .65f * wide).coerceIn(0f, 1f))),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(36.dp).graphicsLayer { rotationZ = -20f * lens; scaleX = 1f + .14f * lens; scaleY = scaleX }, Alignment.Center) { Ic("search", size = 17.dp, tint = if (over) Nn.Tx else Nn.Soft) }
            Row(Modifier.wrapContentWidth(Alignment.Start, unbounded = true).graphicsLayer { alpha = wide.coerceIn(0f, 1f) }, Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                Text("Cari", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                Box(Modifier.width(3.dp)); KeyCap("Ctrl", small = true); KeyCap("K", small = true)
            }
        }
    }
}
