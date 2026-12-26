package com.ninonime.desktop.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.PosterCard

@Composable
fun ResultGrid(result: SearchResult, state: LazyGridState, onOpen: (Anime) -> Unit) {
    val m = LocalMetrics.current
    // hasil yang menyusul bisa masuk di atas kartu pertama: selama belum digulir, daftarnya tetap menampilkan yang teratas
    DisposableEffect(result.items) {
        if (!state.isScrollInProgress && state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0) state.requestScrollToItem(0)
        onDispose {}
    }
    LazyVerticalGrid(
        GridCells.Fixed(m.posters.count), Modifier.fillMaxSize(), state, PaddingValues(top = 8.dp, bottom = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(m.gap.dp), verticalArrangement = Arrangement.spacedBy((m.gap + 6).dp),
    ) {
        val list = result.items
        if (list == null) items(m.posters.count * 3) { Box(Modifier.aspectRatio(2f / 3f).background(Nn.S1, RoundedCornerShape(m.radius.dp))) }
        else {
            items(list, key = { it.id }) { a -> PosterCard(a, m.posters.width, Modifier.animateItem()) { onOpen(a) } }
            if (result.loading || result.failed) item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
                    if (result.failed) GhostButton("Muat lagi", icon = "refresh") { result.next() } else CircularProgressIndicator(Modifier.size(26.dp), Nn.Red, 3.dp)
                }
            }
        }
    }
}
