package com.ninonime.desktop.shell

import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Tab
import com.ninonime.desktop.theme.Art
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.press

/** Pencarian di tengah. Di jendela sempit: logo di kiri dan pencarian tinggal ikonnya. */
@Composable
fun TopBar() {
    val m = LocalMetrics.current
    val nav = LocalNavigator.current
    val home = remember { MutableInteractionSource() }
    Row(Modifier.fillMaxWidth().height(m.topBar.dp).padding(horizontal = m.pad.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        if (m.compact) {
            Image(Art.logo, "NinoNime, ke Beranda", Modifier.height(30.dp).press(home, RoundedCornerShape(8.dp)) { nav.open(Tab.HOME) })
            Row(verticalAlignment = Alignment.CenterVertically) { ComicDoorSmall(); IconBtn("search", "Cari") { nav.search() } }
        } else Box(Modifier.fillMaxWidth(), Alignment.Center) { SearchField(Modifier.widthIn(max = (m.width * .36f).coerceIn(260f, 640f).dp), if (nav.inComics) "Cari manga, manhwa, atau manhua" else "Cari anime, drama, atau film") }
    }
}
