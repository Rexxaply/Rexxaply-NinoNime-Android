package com.ninonime.desktop.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.nav.AppState
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.theme.NinoColors

@Composable
fun TopBar(state: AppState) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ state.sidebarExpanded = !state.sidebarExpanded }) { Icon(Icons.Rounded.Menu, "Sidebar (Ctrl+B)", tint = NinoColors.TextMuted) }
        Spacer(Modifier.size(8.dp))
        Box(Modifier.weight(1f)) { Row(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().height(38.dp).clip(RoundedCornerShape(10.dp)).background(NinoColors.SurfaceHigh).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = NinoColors.TextMuted, modifier = Modifier.size(18.dp))
            Box(Modifier.weight(1f).padding(start = 10.dp), contentAlignment = Alignment.CenterStart) {
                if (state.query.isEmpty()) Text("Cari judul…  (Ctrl+K)", color = NinoColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
                BasicTextField(
                    value = state.query, onValueChange = state::search, singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = NinoColors.TextPrimary),
                    cursorBrush = SolidColor(NinoColors.Accent),
                    modifier = Modifier.fillMaxWidth().focusRequester(state.searchFocus),
                )
            }
        } }
        Box(
            Modifier.padding(start = 12.dp).size(34.dp).clip(CircleShape).background(NinoColors.Accent.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center,
        ) { Text("T", color = NinoColors.TextPrimary, style = MaterialTheme.typography.labelLarge) }
    }
}
