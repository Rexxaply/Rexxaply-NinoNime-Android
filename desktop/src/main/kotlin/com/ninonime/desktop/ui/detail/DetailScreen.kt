package com.ninonime.desktop.ui.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.ninonime.app.data.Anime
import com.ninonime.app.data.CommentJump
import com.ninonime.app.data.WatchHistory
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.player.Player
import com.ninonime.desktop.ui.comment.CommentSection

@Composable
fun DetailScreen(start: Anime) {
    val nav = LocalNavigator.current
    val model = remember(start.id) { DetailModel.of(start) }
    LaunchedEffect(model) { model.load() }
    val room = remember(start.id) { CommentJump.take(start.id) }
    DetailContent(
        DetailData(model.anime, model.episodes, model.thumbs, model.related, model.error, WatchHistory.entries.firstOrNull { it.animeId == start.id }),
        onPlay = { n -> Player.watch(model.anime, n) }, onOpen = nav::open, onRetry = model::load, jump = room != null, comments = { eps -> CommentSection(model.anime, eps.all.asReversed(), room ?: 0) }, save = { SaveButton(model.anime) },
    )
}
