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
import com.ninonime.desktop.layout.WindowMode
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Tab
import com.ninonime.desktop.theme.Art
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.press

/** Logo, kembali, dan pencarian. Di jendela sempit pencarian tinggal ikonnya. */
@Composable
fun TopBar() {
    val m = LocalMetrics.current
    val nav = LocalNavigator.current
    val home = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().height(m.topBar.dp).padding(horizontal = if (m.compact) 14.dp else 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(Art.logo, "NinoNime, ke Beranda", Modifier.height(30.dp).press(home, RoundedCornerShape(8.dp)) { nav.open(Tab.HOME) })
        IconBtn("back", "Kembali", enabled = nav.canBack) { nav.back() }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (!m.compact) SearchField(Modifier.widthIn(max = (m.width * .34f).coerceIn(240f, 620f).dp), if (m.mode == WindowMode.SMALL) "Cari" else "Cari anime, drama, atau film")
        }
        if (m.compact) IconBtn("search", "Cari") { nav.search() }
        else Box(Modifier.widthIn(min = 80.dp))
    }
}
