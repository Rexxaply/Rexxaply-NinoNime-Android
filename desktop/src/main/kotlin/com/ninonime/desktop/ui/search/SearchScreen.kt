package com.ninonime.desktop.ui.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.source.drama.DramaSource
import com.ninonime.desktop.nav.LocalNavigator
import kotlinx.coroutines.delay

/** Kata kunci dipakai setelah berhenti mengetik; ganti kategori atau jenis langsung berlaku. Kosong = daftar terpopuler. */
@Composable
fun SearchScreen() {
    val nav = LocalNavigator.current
    var applied by remember { mutableStateOf(SearchQuery.text.trim()) }
    LaunchedEffect(SearchQuery.text) { if (SearchQuery.text.trim() != applied) { delay(400); applied = SearchQuery.text.trim() } }
    val key = SearchKey(SearchQuery.category, applied, SearchQuery.type)
    val result = remember(key) { SearchModel.of(key) }
    LaunchedEffect(result) { if (result.items == null) result.next() }
    SearchContent(
        result, categories = listOfNotNull(ContentCategory.ANIME, ContentCategory.DONGHUA, ContentCategory.DRAMA.takeIf { DramaSource.visible }), onOpen = nav::open,
    )
}
