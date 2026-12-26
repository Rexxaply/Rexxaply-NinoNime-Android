package com.ninonime.desktop.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.ninonime.desktop.platform.WindowControl
import com.ninonime.desktop.player.Phase
import com.ninonime.desktop.player.Player
import com.ninonime.desktop.player.ServerGroup
import com.ninonime.desktop.player.ServerQuality
import com.ninonime.desktop.ui.download.AlqanimeBatchDialog

/** Halaman menonton; menutupi seluruh aplikasi selama [Player] terbuka. */
@Composable
fun PlayerScreen() {
    val model = Player.model ?: return
    val eps = Player.episodes ?: return
    LaunchedEffect(eps) { Player.pushEpisodes() }
    var batch by remember(model.anime.id) { mutableStateOf(false) }
    val actions = remember(batch) {
        object : PlayerEvents {
            override fun back() { Player.back() }
            override fun episode(n: Int) = Player.openEpisode(n)
            override fun server(g: ServerGroup) = Player.openGroup(g)
            override fun quality(q: ServerQuality) = Player.openQuality(q)
            override fun auto(on: Boolean) = Player.chooseAuto(on)
            override fun retry() = Player.retry()
            override fun replay() = Player.replay()
            override fun downloadBatch() { batch = true }
        }
    }
    Box(Modifier.fillMaxSize()) {
        PlayerContent(
            PlayerView(
                model.anime, eps, model.thumbs, Player.episode, Player.phase, Player.groups, Player.group, Player.quality, Player.hidden,
                { if (Player.durMs > 0) Player.posMs.toFloat() / Player.durMs else 0f }, Player.autoNext, Player.nextEpisode,
            ),
            Player.panel && Player.guest == null && !WindowControl.full, actions,
        ) { modifier -> VideoSurface(modifier, Player.cursor, PlayerMouse, Player::attach) }
        if (batch) AlqanimeBatchDialog(model.anime) { batch = false }
    }
}

private val PlayerMouse = object : VideoPointer {
    override fun move(x: Int, y: Int) = Player.point(x, y)
    override fun press(x: Int, y: Int, down: Boolean) = Player.click(x, y, down)
    override fun wheel(up: Boolean) = Player.key(if (up) "WHEEL_UP" else "WHEEL_DOWN")
    override fun leave() = Player.key("MOUSE_LEAVE")
    override fun back() { Player.back() }
}

internal val Phase.showsVideo get() = this is Phase.Playing
