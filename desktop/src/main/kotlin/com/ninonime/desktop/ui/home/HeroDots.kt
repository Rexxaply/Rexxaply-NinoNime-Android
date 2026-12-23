package com.ninonime.desktop.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Penanda giliran banner. Yang sedang tampil memanjang dan terisi sampai waktunya berganti. */
@Composable
fun HeroDots(count: Int, at: Int, fill: () -> Float, modifier: Modifier = Modifier, onPick: (Int) -> Unit) = Row(modifier) {
    repeat(count) { i ->
        val src = remember { MutableInteractionSource() }
        val w by animateFloatAsState(if (i == at) 34f else if (src.hovered()) 14f else 8f, spring(dampingRatio = .65f, stiffness = 340f))
        // bidang kliknya lebih besar daripada garisnya
        Box(Modifier.semantics { contentDescription = "Rekomendasi ${i + 1}" }.press(src, RoundedCornerShape(8.dp)) { onPick(i) }.height(22.dp).padding(horizontal = 4.dp), Alignment.Center) {
            Box(Modifier.width(w.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = .30f))) {
                if (i == at) Box(Modifier.fillMaxWidth().fillMaxHeight().graphicsLayer { transformOrigin = TransformOrigin(0f, .5f); scaleX = fill() }.background(Nn.Red))
            }
        }
    }
}
