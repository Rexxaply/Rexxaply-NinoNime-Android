package com.ninonime.app.ui.komik

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import com.ninonime.app.data.komik.KOMIK_SOURCES
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.delay

private val TYPES = listOf("" to "Semua", "manga" to "Manga", "manhwa" to "Manhwa", "manhua" to "Manhua")
private val STATUSES = listOf("" to "Semua status", "ongoing" to "Berjalan", "completed" to "Tamat")

/** Cari komik: kata kunci (jeda 500 ms setelah berhenti mengetik) + sumber + tipe + status. */
@Composable
fun KomikSearch(onOpen: (src: String, id: String) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    var applied by rememberSaveable { mutableStateOf("") }
    var src by rememberSaveable { mutableStateOf(KOMIK_SOURCES.first().id) }
    var type by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("") }
    val st = remember { KomikListState() }
    val grid = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    LaunchedEffect(q) { if (q != applied) { delay(500); applied = q } }
    fun load() = st.more(scope) { p -> KomikApi.browse(src, q = applied.trim(), type = type, status = status, page = p) }
    LaunchedEffect(applied, src, type, status) { st.reset(); load() }
    KomikGrid(st, onOpen = { onOpen(it.src, it.id) }, onLoad = ::load, gridState = grid, empty = "Komik tidak ditemukan.") {
        Column {
            KomikHeader("Cari")
            Spacer(Modifier.height(14.dp))
            val shape = RoundedCornerShape(14.dp)
            BasicTextField(
                q, { q = it }, singleLine = true, textStyle = TextStyle(color = Nn.Tx, fontSize = 15.sp), cursorBrush = SolidColor(Nn.Gold),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { applied = q; focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).padding(horizontal = 14.dp, vertical = 13.dp),
                decorationBox = { inner -> Box { if (q.isEmpty()) Text("Cari judul komik…", color = Nn.Mu, fontSize = 15.sp); inner() } },
            )
            Spacer(Modifier.height(12.dp))
            SourceChips(src) { src = it }
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(0.dp)) {
                items(TYPES, key = { "t" + it.first }) { (k, n) -> KomikChip(n, type == k) { type = k } }
                items(STATUSES, key = { "s" + it.first }) { (k, n) -> KomikChip(n, status == k) { status = k } }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}
