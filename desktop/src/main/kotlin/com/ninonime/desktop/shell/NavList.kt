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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.nav.Tab
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.theme.clear
import com.ninonime.desktop.ui.common.Glyph
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

private const val ITEM = 48f
private const val GAP = 6f

/**
 * Menu utama. Menu yang dibuka ditandai pita merah polos yang keluar dari tepi jendela. Ujung depannya bergerak lebih cepat daripada ujung
 * belakangnya, jadi pitanya memanjang selama berpindah. [open] 0 = hanya ikon, 1 = dengan tulisan; [edge] = jarak menu ke tepi jendela (dp).
 */
@Composable
fun NavList(current: Tab?, edge: Float, open: () -> Float, onPick: (Tab) -> Unit) {
    val goal = (current?.ordinal ?: 0).toFloat()
    val quick by animateFloatAsState(goal, spring(dampingRatio = .8f, stiffness = 620f))
    val slow by animateFloatAsState(goal, spring(dampingRatio = .86f, stiffness = 190f))
    val lit by animateFloatAsState(if (current != null) 1f else 0f)
    Column(
        Modifier.fillMaxWidth().drawBehind {
            val step = (ITEM + GAP).dp.toPx(); val x = -edge.dp.toPx(); val r = 15.dp.toPx()
            val top = minOf(quick, slow) * step + 2.dp.toPx(); val bottom = maxOf(quick, slow) * step + (ITEM - 2).dp.toPx()
            // ujung kirinya di luar jendela, jadi hanya sisi kanannya yang terlihat membulat
            drawRoundRect(Nn.Red, Offset(x - r, top), Size(size.width - x + r, bottom - top), CornerRadius(r), alpha = lit)
        },
        verticalArrangement = Arrangement.spacedBy(GAP.dp),
    ) { Tab.entries.forEach { t -> NavItem(t, t == current, open) { onPick(t) } } }
}

@Composable
private fun NavItem(tab: Tab, selected: Boolean, open: () -> Float, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val over = src.hovered()
    val bg by animateColorAsState(if (over && !selected) Color.White.copy(alpha = .07f) else Color.White.clear())
    val color by animateColorAsState(if (selected) Color.White else if (over) Nn.Tx else Nn.Mu)
    // ikonnya melonjak saat dipilih dan sedikit membesar saat didekati
    val pop by animateFloatAsState(if (selected) 1.14f else if (over) 1.08f else 1f, spring(dampingRatio = .38f, stiffness = 380f))
    val lean by animateFloatAsState(if (over && !selected) -8f else 0f, spring(dampingRatio = .4f, stiffness = 300f))
    Row(
        Modifier.fillMaxWidth().height(ITEM.dp).semantics { this.selected = selected; contentDescription = tab.label }
            .press(src, RoundedCornerShape(16.dp), role = Role.Tab, onClick = onClick).background(bg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(ITEM.dp).height(ITEM.dp), Alignment.Center) { Box(Modifier.graphicsLayer { scaleX = pop; scaleY = pop; rotationZ = lean }) { Glyph(tab.icon, if (selected || over) Nn.Gold else color.copy(alpha = .55f), 23.dp, color) } }
        NavLabel(tab.label, color, open)
    }
}

/** Tulisan di samping ikon; memudar dan bergeser masuk mengikuti terbukanya menu. */
@Composable
internal fun NavLabel(text: String, color: Color, open: () -> Float) = Box(Modifier.weightless().graphicsLayer { alpha = open(); translationX = (1 - open()) * -14.dp.toPx() }) {
    Text(text, Modifier.padding(start = 6.dp), fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1, softWrap = false)
}

private fun Modifier.weightless() = wrapContentWidth(Alignment.Start, unbounded = true)
