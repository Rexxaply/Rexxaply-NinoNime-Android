package com.ninonime.app.ui.komik

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.komik.KOMIK_SOURCES
import com.ninonime.app.data.komik.KomikApi

private val SORTS = listOf("update" to "Terbaru", "popular" to "Populer")

/** Beranda Mode Baca: daftar komik per sumber dengan urutan Terbaru/Populer. */
@Composable
fun KomikHome(onOpen: (src: String, id: String) -> Unit) {
    var src by rememberSaveable { mutableStateOf(KOMIK_SOURCES.first().id) }
    var sort by rememberSaveable { mutableStateOf("update") }
    val st = remember { KomikListState() }
    val grid = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    fun load() = st.more(scope) { p -> KomikApi.browse(src, sort = sort, page = p) }
    LaunchedEffect(src, sort) { st.reset(); load() }
    KomikGrid(st, onOpen = { onOpen(it.src, it.id) }, onLoad = ::load, gridState = grid, empty = "Belum ada komik dari sumber ini.") {
        Column {
            KomikHeader()
            Spacer(Modifier.height(16.dp))
            SourceChips(src) { src = it }
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 0.dp)) {
                items(SORTS, key = { it.first }) { (k, n) -> KomikChip(n, sort == k) { sort = k } }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}
