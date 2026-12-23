package com.ninonime.desktop.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.ninonime.desktop.platform.WindowControl
import com.ninonime.desktop.player.Phase
import com.ninonime.desktop.player.Player

/** Halaman menonton; menutupi seluruh aplikasi selama [Player] terbuka. */
@Composable
fun PlayerScreen() {
    val model = Player.model ?: return
    val eps = Player.episodes ?: return
    LaunchedEffect(eps) { Player.pushEpisodes() }
    PlayerContent(
        PlayerView(
            model.anime, eps, model.thumbs, Player.episode, Player.phase, Player.streams, Player.hidden, Player.server, Player.variant, Player.failed,
            if (Player.durMs > 0) Player.posMs.toFloat() / Player.durMs else 0f, Player.autoNext, Player.nextEpisode,
        ),
        Player.panel && !WindowControl.full, PlayerActions,
    ) { modifier -> VideoSurface(modifier, Player.cursor, PlayerMouse, Player::attach) }
}

private val PlayerActions = object : PlayerEvents {
    override fun back() { Player.back() }
    override fun episode(n: Int) = Player.openEpisode(n)
    override fun server(i: Int) = Player.openServer(i)
    override fun variant(i: Int) = Player.openVariant(i)
    override fun auto(on: Boolean) = Player.chooseAuto(on)
    override fun retry() = Player.retry()
    override fun replay() = Player.replay()
}

private val PlayerMouse = object : VideoPointer {
    override fun move(x: Int, y: Int) = Player.point(x, y)
    override fun press(x: Int, y: Int, down: Boolean) = Player.click(x, y, down)
    override fun wheel(up: Boolean) = Player.key(if (up) "WHEEL_UP" else "WHEEL_DOWN")
    override fun leave() = Player.key("MOUSE_LEAVE")
    override fun back() { Player.back() }
}

internal val Phase.showsVideo get() = this is Phase.Playing
