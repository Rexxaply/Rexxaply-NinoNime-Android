package com.ninonime.app.ui.screens.leader

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Saklar periode: indikator tebal yang "meregang" — sisi depan bergerak cepat, sisi belakang menyusul (morph ala iOS). */
@Composable
internal fun PeriodSwitch(labels: List<String>, sel: Int, onSel: (Int) -> Unit) {
    val segW = 44.dp; val h = 30.dp
    var prev by remember { mutableIntStateOf(sel) }
    val right = sel >= prev
    LaunchedEffect(sel) { prev = sel }
    val left by animateFloatAsState(sel.toFloat(), spring(.78f, if (right) 240f else 560f), label = "indL")
    val rightEdge by animateFloatAsState(sel + 1f, spring(.78f, if (right) 560f else 240f), label = "indR")
    Box(Modifier.height(h).width(segW * labels.size).clip(CircleShape).background(Color(0x40000000))) {
        Box(
            Modifier.offset(x = segW * left).width(segW * (rightEdge - left)).fillMaxHeight().padding(2.dp).clip(CircleShape).background(TEAL),
        )
        Row(Modifier.fillMaxSize()) {
            for ((i, p) in labels.withIndex()) {
                val on = i == sel
                val col by animateFloatAsState(if (on) 1f else 0f, tween(200), label = "swTx")
                Box(
                    Modifier.width(segW).fillMaxHeight().clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onSel(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(p, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = lerpColor(Color(0xFF8FB9C4), Color(0xFF062B36), col), maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

private fun lerpColor(a: Color, b: Color, f: Float) = androidx.compose.ui.graphics.lerp(a, b, f)

@Composable
internal fun Dots(count: Int, sel: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until count) {
            val w by animateDpAsState(if (i == sel) 16.dp else 5.dp, spring(.8f, 400f), label = "dot")
            Box(Modifier.padding(horizontal = 2.dp).height(5.dp).width(w).clip(CircleShape).background(if (i == sel) TEAL else Color.White.copy(alpha = .25f)))
        }
    }
}

