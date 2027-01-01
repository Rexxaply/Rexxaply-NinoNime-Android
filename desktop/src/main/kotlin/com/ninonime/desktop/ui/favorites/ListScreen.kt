package com.ninonime.desktop.ui.favorites

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.AnimeLists
import com.ninonime.app.ui.common.CoverArt
import com.ninonime.app.ui.common.ListEditor
import com.ninonime.app.ui.common.ListPage
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.Panel

/** Sampul untuk tampilan koleksi dari [ListPage] dan kawan-kawannya. */
internal val ListArt: CoverArt = { url, title, m -> Cover(url, title, 240f, m) }

/** Isi satu koleksi buatan sendiri. */
@Composable
internal fun ListScreen(id: Long) {
    val nav = LocalNavigator.current; val m = LocalMetrics.current; var editing by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        ListPage(id, ListArt, m.posters.count, m.pad.dp, onBack = { nav.back() }, onEdit = { editing = true }, onOpen = nav::open)
        AnimeLists.find(id)?.let { x -> if (editing) Panel("Ubah koleksi", { editing = false }) { ListEditor(x) { editing = false } } }
    }
}
