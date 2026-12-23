package com.ninonime.desktop.shell

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Tab
import com.ninonime.desktop.theme.Art
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.press

/** Baris atas tanpa latar: pencarian yang tinggal ikon, lalu tombol jendela. Bagian kosongnya menggeser jendela ([titleDrag]). Di jendela sempit logonya di kiri. */
@Composable
fun TopBar() {
    val m = LocalMetrics.current
    val nav = LocalNavigator.current
    val home = remember { MutableInteractionSource() }
    val framed = LocalFrame.current != null
    Row(Modifier.fillMaxWidth().height(m.topBar.dp).padding(start = m.pad.dp, end = if (framed) 6.dp else m.pad.dp), verticalAlignment = Alignment.CenterVertically) {
        if (m.compact) Image(if (m.width < 520) Art.icon else Art.logo, "NinoNime, ke Beranda", Modifier.height(28.dp).press(home, RoundedCornerShape(8.dp)) { nav.open(Tab.HOME) })
        Spacer(Modifier.weight(1f))
        if (m.compact) { ComicDoorSmall(); IconBtn("search", "Cari", size = 40.dp) { nav.search() } } else SearchOrb()
        TalkButtons()
        if (framed) Spacer(Modifier.width(8.dp))
        WindowButtons()
    }
}

/** Bayangan di balik baris atas, muncul begitu halaman yang gambarnya sampai ke tepi mulai digulir. */
@Composable
internal fun BarShade(shown: () -> Float) = Box(Modifier.fillMaxWidth().height((LocalMetrics.current.topBar * 1.5f).dp).graphicsLayer { alpha = shown().coerceIn(0f, 1f) }.background(Brush.verticalGradient(listOf(Nn.Bg.copy(alpha = .96f), Nn.Bg.copy(alpha = .7f), Color.Transparent))))
