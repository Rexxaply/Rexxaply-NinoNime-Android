package com.ninonime.desktop.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Tab
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Glyph
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Menu bawah di jendela sesempit HP, dengan penanda yang sama meluncur ke samping. */
@Composable
fun BottomNav() {
    val m = LocalMetrics.current
    val nav = LocalNavigator.current
    val at by animateFloatAsState(nav.tab.ordinal.toFloat(), spring(dampingRatio = .7f, stiffness = 320f))
    Row(Modifier.fillMaxWidth().height(m.bottomNav.dp).background(Color(0xFF0F1622)).drawBehind {
        val cell = size.width / Tab.entries.size; val w = 58.dp.toPx(); val h = 42.dp.toPx()
        val x = cell * at + (cell - w) / 2; val y = (size.height - h) / 2
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFFF0383F), Color(0xFFB3161D)), Offset(x, y), Offset(x + w, y + h)), Offset(x, y), Size(w, h), CornerRadius(16.dp.toPx()))
    }) { Tab.entries.forEach { t -> Item(t, nav.tab == t) { nav.open(t) } } }
}

@Composable
private fun RowScope.Item(tab: Tab, selected: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val color by animateColorAsState(if (selected) Color.White else if (src.hovered()) Nn.Tx else Nn.Mu)
    val pop by animateFloatAsState(if (selected) 1.12f else 1f, spring(dampingRatio = .38f, stiffness = 380f))
    Box(Modifier.weight(1f).fillMaxHeight().semantics { this.selected = selected; contentDescription = tab.label }.press(src, RoundedCornerShape(16.dp), role = Role.Tab, onClick = onClick), Alignment.Center) {
        Box(Modifier.graphicsLayer { scaleX = pop; scaleY = pop }) { Glyph(tab.icon, if (selected) Nn.Gold else color.copy(alpha = .55f), 23.dp, color) }
    }
}
