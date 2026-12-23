package com.ninonime.desktop.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.layout.HeroLayout
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn

/** Tempat banner selama dimuat; tingginya sama supaya halaman tidak melompat. */
@Composable
fun HeroSkeleton() {
    val m = LocalMetrics.current
    val l = HeroLayout(m, 6)
    Box(Modifier.padding(top = m.topBar.dp).fillMaxWidth().height(l.height.dp)) {
        for (d in 0..l.next) {
            val s = l.spot(d)
            val h = l.coverH * s.scale
            Box(Modifier.offset(s.x.dp, (l.top + l.coverH - h).dp).size((l.coverW * s.scale).dp, h.dp).background(Nn.S1, RoundedCornerShape(20.dp)))
        }
    }
}
