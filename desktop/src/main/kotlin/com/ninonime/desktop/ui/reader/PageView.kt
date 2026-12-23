package com.ninonime.desktop.ui.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.komik.PageStore
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.GhostButton
import kotlin.math.roundToInt

/** Satu halaman selebar [width]. Tempatnya disediakan dulu dengan perbandingan [guess] supaya yang di bawahnya tidak meloncat jauh. */
@Composable
internal fun PageView(url: String, number: Int, width: Dp, guess: Float, onRatio: (Float) -> Unit) {
    val px = with(LocalDensity.current) { width.roundToPx() }
    var again by remember(url) { mutableIntStateOf(0) }
    var image by remember(url) { mutableStateOf(PageStore.cached(url, px)) }
    var failed by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url, px, again) {
        failed = false
        val p = PageStore.load(url, px)
        if (p != null) { image = p; onRatio(p.ratio) } else if (image == null) failed = true
    }
    val p = image
    Box(Modifier.width(width).aspectRatio(p?.ratio ?: guess).background(if (p == null) Nn.S1 else Color.Black), Alignment.Center) {
        if (p != null) Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Halaman $number" }) {
            // batas potongannya dibulatkan bersama, jadi tidak ada garis di sambungannya
            val k = size.height / p.height; var y = 0
            for (s in p.slices) {
                val a = (y * k).roundToInt(); val b = ((y + s.height) * k).roundToInt(); y += s.height
                drawImage(s, IntOffset.Zero, IntSize(s.width, s.height), IntOffset(0, a), IntSize(size.width.roundToInt(), b - a), filterQuality = FilterQuality.Medium)
            }
        } else if (failed) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Halaman $number belum bisa dimuat", color = Nn.Mu, fontSize = 14.sp)
            GhostButton("Coba lagi", icon = "refresh") { again++ }
        } else Text("$number", color = Nn.Line, fontSize = 54.sp, fontWeight = FontWeight.Bold)
    }
}
