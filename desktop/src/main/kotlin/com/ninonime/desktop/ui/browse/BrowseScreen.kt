package com.ninonime.desktop.ui.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Route

/** Halaman "Lihat semua" untuk satu jenis daftar. */
@Composable
fun BrowseScreen(route: Route.Browse) {
    val nav = LocalNavigator.current
    var sort by rememberSaveable { mutableStateOf("new") }
    var genre by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf("") }
    val key = BrowseKey(route.kind, route.q, sort, genre, cat)
    val list = remember(key) { BrowseModel.of(key) }
    LaunchedEffect(list) { if (list.items == null) list.next() }
    BrowseContent(key, list, { sort = it }, { genre = if (genre == it) "" else it }, { cat = it }, nav::open)
}
