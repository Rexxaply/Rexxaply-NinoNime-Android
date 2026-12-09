package com.ninonime.desktop.ui.shell

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Theaters
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.data.Category
import com.ninonime.desktop.nav.AppState
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.theme.NinoColors

private class NavEntry(val route: Route, val label: String, val icon: ImageVector)

private val main = listOf(
    NavEntry(Route.Home, "Beranda", Icons.Rounded.Home),
    NavEntry(Route.Browse(Category.ANIME), "Anime", Icons.Rounded.Movie),
    NavEntry(Route.Browse(Category.DONGHUA), "Donghua", Icons.Rounded.LiveTv),
    NavEntry(Route.Browse(Category.DRAMA), "Drama", Icons.Rounded.Theaters),
    NavEntry(Route.Schedule, "Jadwal", Icons.Rounded.CalendarMonth),
    NavEntry(Route.Search, "Pencarian", Icons.Rounded.Search),
)
private val account = NavEntry(Route.Account, "Akun / Pengaturan", Icons.Rounded.AccountCircle)

@Composable
fun Sidebar(state: AppState) {
    val width by animateDpAsState(if (state.sidebarExpanded) 220.dp else 72.dp, tween(180))
    Column(
        Modifier.width(width).fillMaxHeight().background(NinoColors.Surface).padding(horizontal = 12.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(NinoColors.Accent), contentAlignment = Alignment.Center) {
                Text("N", color = Color(0xFF10101A), fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
            }
            if (state.sidebarExpanded) Text("NinoNime", color = NinoColors.TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 12.dp), maxLines = 1)
        }
        Spacer(Modifier.height(10.dp))
        main.forEach { NavItem(it, state.section == it.route, state.sidebarExpanded) { state.root(it.route) } }
        Spacer(Modifier.weight(1f))
        NavItem(account, state.section == account.route, state.sidebarExpanded) { state.root(account.route) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NavItem(e: NavEntry, selected: Boolean, expanded: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val bg = when { selected -> NinoColors.Accent.copy(alpha = 0.18f); hovered -> NinoColors.SurfaceHigh; else -> Color.Transparent }
    val tint = if (selected) NinoColors.Accent else NinoColors.TextMuted
    val row: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(10.dp)).background(bg)
                .hoverable(source).clickable(interactionSource = source, indication = null, onClick = onClick).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(e.icon, e.label, tint = tint, modifier = Modifier.size(22.dp))
            if (expanded) Text(e.label, color = if (selected) NinoColors.TextPrimary else NinoColors.TextMuted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, modifier = Modifier.padding(start = 14.dp))
        }
    }
    if (expanded) row() else TooltipArea(
        tooltip = { Surface(shape = RoundedCornerShape(6.dp), color = NinoColors.SurfaceHigh) { Text(e.label, color = NinoColors.TextPrimary, modifier = Modifier.padding(8.dp), style = MaterialTheme.typography.labelMedium) } },
        delayMillis = 400,
    ) { row() }
}
