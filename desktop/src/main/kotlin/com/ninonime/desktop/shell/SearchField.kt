package com.ninonime.desktop.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.komik.ComicTab
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.nav.Tab
import com.ninonime.desktop.theme.Jakarta
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.search.SearchQuery

/** Kolom cari. Mulai mengetik langsung membuka halaman Cari. */
@Composable
fun SearchField(modifier: Modifier = Modifier, placeholder: String) {
    val nav = LocalNavigator.current
    val src = remember { MutableInteractionSource() }
    val focus = remember { FocusRequester() }
    val focused by src.collectIsFocusedAsState()
    LaunchedEffect(nav.searchFocus) { if (nav.searchFocus > 0) runCatching { focus.requestFocus() } }
    // di Ninokuu kolom yang sama mencari komik
    val text = if (nav.inComics) Comics.query.q else SearchQuery.text
    val type: (String) -> Unit = { t ->
        if (nav.inComics) { Comics.query = Comics.query.copy(q = t.take(60)); if (nav.current != Route.Comics || Comics.tab != ComicTab.FIND) nav.comics(ComicTab.FIND) }
        else { SearchQuery.text = t.take(60); if (nav.current != Route.Search) nav.open(Tab.SEARCH) }
    }
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier.fillMaxWidth().height(40.dp).background(Nn.S1, shape).border(if (focused) 2.dp else 1.dp, if (focused) Nn.Gold else Nn.Line, shape).padding(start = 14.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Ic("search", size = 17.dp, tint = Nn.Mu)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (text.isEmpty()) Text(placeholder, color = Nn.Mu, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                text, type,
                Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = placeholder },
                singleLine = true, interactionSource = src, cursorBrush = SolidColor(Nn.Gold), textStyle = TextStyle(fontFamily = Jakarta, fontSize = 13.5.sp, color = Nn.Tx),
            )
        }
        if (text.isNotEmpty()) IconBtn("x", "Hapus pencarian", tint = Nn.Mu, size = 32.dp) { if (nav.inComics) Comics.query = Comics.query.copy(q = "") else SearchQuery.text = "" }
        else if (!focused) Row(Modifier.padding(end = 8.dp), Arrangement.spacedBy(4.dp)) { KeyCap("Ctrl", small = true); KeyCap("K", small = true) }
    }
}
