package com.ninonime.desktop.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Tab

@Composable
fun BottomNav() {
    val m = LocalMetrics.current
    val nav = LocalNavigator.current
    Row(Modifier.fillMaxWidth().height(m.bottomNav.dp), Arrangement.SpaceAround, Alignment.CenterVertically) {
        Tab.entries.forEach { t -> NavItem(t, nav.tab == t, m.mode) { nav.open(t) } }
    }
}
