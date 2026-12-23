package com.ninonime.desktop.ui.profile

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

internal val PanelShape = RoundedCornerShape(16.dp)
private val ButtonShape = RoundedCornerShape(12.dp)

@Composable
internal fun Caption(text: String) = Text(text, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = LocalSkin.current.soft)

/** Judul kecil dengan isinya. */
@Composable
internal fun Entry(title: String, body: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(5.dp)) { Caption(title); body() }

@Composable
internal fun Quiet(text: String) = Text(text, Modifier.fillMaxWidth().padding(vertical = 34.dp), fontSize = 14.sp, color = LocalSkin.current.mute, textAlign = TextAlign.Center)

/** Baris di atas lembar tembus pandang; sedikit lebih terang saat didekati kursor. */
@Composable
internal fun RowPanel(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val k = LocalSkin.current; val src = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (onClick != null && src.hovered()) k.panel.copy(alpha = (k.panel.alpha * 1.6f).coerceAtMost(1f)) else k.panel)
    Box(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.press(src, PanelShape, onClick = onClick) else Modifier).background(bg, PanelShape).padding(12.dp)) { content() }
}

@Composable
internal fun SkinButton(text: String, icon: String, modifier: Modifier = Modifier, main: Boolean = false, onClick: () -> Unit) {
    val k = LocalSkin.current; val src = remember { MutableInteractionSource() }
    val base = if (main) k.button else k.panel
    val bg by animateColorAsState(if (src.hovered()) base.copy(alpha = if (main) .88f else (base.alpha * 1.6f).coerceAtMost(1f)) else base)
    val on = if (main) k.onButton else k.text
    Row(modifier.press(src, ButtonShape, onClick = onClick).height(42.dp).background(bg, ButtonShape).padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        Ic(icon, size = 17.dp, tint = on)
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = on, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun SkinIcon(icon: String, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val k = LocalSkin.current; val src = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (src.hovered()) k.panel.copy(alpha = (k.panel.alpha * 1.8f).coerceAtMost(1f)) else k.panel)
    Box(modifier.size(38.dp).semantics { contentDescription = label }.press(src, ButtonShape, onClick = onClick).background(bg, ButtonShape), Alignment.Center) { Ic(icon, size = 18.dp, tint = k.text) }
}

/** Tab bergaris bawah; garisnya meluncur dan melebar mengikuti tulisan tab yang dipilih. */
@Composable
internal fun SkinTabs(labels: List<String>, now: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val k = LocalSkin.current; val px = LocalDensity.current.density
    val spots = remember(labels) { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val spot = spots[now] ?: (0f to 0f)
    val x by animateFloatAsState(spot.first, spring(dampingRatio = .74f, stiffness = 420f)); val w by animateFloatAsState(spot.second, spring(dampingRatio = .8f, stiffness = 420f))
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp).background(k.line))
        Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
            labels.forEachIndexed { i, t ->
                val src = remember { MutableInteractionSource() }
                val tint by animateColorAsState(if (i == now || src.hovered()) k.text else k.mute)
                Text(t, Modifier.onPlaced { spots[i] = it.positionInParent().x / px to it.size.width / px }.press(src, RoundedCornerShape(8.dp)) { onPick(i) }.hoverable(src).semantics { selected = i == now }.padding(vertical = 13.dp), fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = tint, maxLines = 1)
            }
        }
        Box(Modifier.align(Alignment.BottomStart).offset(x = x.dp).width(w.coerceAtLeast(0f).dp).height(3.dp).background(k.tint, RoundedCornerShape(2.dp)))
    }
}
