package com.ninonime.desktop.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.source.drama.DramaSource
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.theme.Look
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.theme.clear
import com.ninonime.desktop.ui.common.Glyph
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.leader.Teal

/** Pintasan ke halaman "Lihat semua" yang paling sering dipakai, masing-masing dengan warnanya sendiri. */
@Composable
fun QuickList(open: () -> Float) {
    val nav = LocalNavigator.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(Modifier.height(30.dp), Alignment.CenterStart) {
            Box(Modifier.padding(horizontal = 12.dp).width(24.dp).height(1.dp).graphicsLayer { alpha = 1 - open() }.background(Nn.Line))
            Text("Jelajah", Modifier.padding(start = 14.dp).graphicsLayer { alpha = open() }, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Nn.Mu, maxLines = 1, softWrap = false)
        }
        for (kind in listOf("season", "donghua", "drama", "movie", "end")) if (kind != "drama" || DramaSource.visible) {
            val look = Look.of(kind)
            QuickItem(look.title, look.icon, look.accent, (nav.place as? Route.Browse)?.kind == kind, open) { nav.shortcut(kind) }
        }
        QuickItem("Top Leaderboard", "leader", Teal, nav.place == Route.Leaders, open) { nav.go(Route.Leaders) }
        QuickItem("Diskusi", "talk", Nn.Gold, nav.place == Route.Discuss, open) { nav.go(Route.Discuss) }
        QuickItem("Shortcut", "keyboard", Nn.Gold, false, open) { nav.help = true }
    }
}

@Composable
private fun QuickItem(label: String, icon: String, accent: Color, on: Boolean, open: () -> Float, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val hot = src.hovered() || on
    val bg by animateColorAsState(if (on) accent.copy(alpha = .16f) else if (hot) Color.White.copy(alpha = .06f) else Color.White.clear())
    val main by animateColorAsState(if (hot) Color.White else Color(0xFFC3CAD8))
    val pop by animateFloatAsState(if (hot) 1.12f else 1f, spring(dampingRatio = .4f, stiffness = 380f))
    val lean by animateFloatAsState(if (hot && !on) -7f else 0f, spring(dampingRatio = .4f, stiffness = 300f))
    Row(Modifier.fillMaxWidth().height(42.dp).semantics { contentDescription = label }.press(src, RoundedCornerShape(14.dp), onClick = onClick).background(bg), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(48.dp), Alignment.Center) {
            Box(Modifier.graphicsLayer { scaleX = pop; scaleY = pop; rotationZ = lean }) { Glyph(icon, accent, 23.dp, main) }
        }
        NavLabel(label, if (hot) Nn.Tx else Nn.Soft, open)
    }
}
