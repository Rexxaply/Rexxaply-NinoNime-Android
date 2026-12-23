package com.ninonime.desktop.ui.update

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ninonime.app.BuildConfig
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.update.Release
import com.ninonime.desktop.update.UpdateStep
import com.ninonime.desktop.update.Updates

/** Pop-up versi baru, tampil di atas halaman mana pun termasuk halaman masuk. */
@Composable
fun UpdateHost() {
    val release = Updates.found
    AnimatedVisibility(Updates.shown && release != null, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .66f)).clickable(remember { MutableInteractionSource() }, null) {}.padding(20.dp), Alignment.Center) {
            Box(Modifier.animateEnterExit(scaleIn(spring(dampingRatio = .68f, stiffness = 340f), .86f), scaleOut(targetScale = .95f))) {
                if (release != null) UpdateCard(release, BuildConfig.VERSION_NAME, Updates.step, Updates::install, Updates::postpone, Updates.size(release))
            }
        }
    }
}

/** Kepala bergambar, lalu isi yang berganti: penawaran, unduhan, pemasangan, atau galat. Catatan versi yang panjang digulir sendiri supaya tombolnya selalu kelihatan. */
@Composable
fun UpdateCard(release: Release, current: String, step: UpdateStep, onInstall: () -> Unit, onLater: () -> Unit, size: Long = release.setup.size) = BoxWithConstraints(contentAlignment = Alignment.Center) {
    val shape = RoundedCornerShape(28.dp)
    val room = (maxHeight - AROUND_NOTES).coerceAtLeast(84.dp)
    Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).verticalScroll(rememberScrollState())) {
        UpdateHeader(current, release.version, step)
        AnimatedContent(
            step, Modifier.fillMaxWidth(), contentKey = { it::class },
            transitionSpec = { (fadeIn(tween(240, 80)) togetherWith fadeOut(tween(120))).using(SizeTransform(clip = false)) },
        ) { s ->
            Column(Modifier.padding(horizontal = 28.dp).padding(top = 20.dp, bottom = 26.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                when (s) {
                    UpdateStep.Offer -> UpdateOffer(release.notes, room, onInstall, onLater)
                    is UpdateStep.Downloading -> UpdateDownload(s.part, size, onLater)
                    UpdateStep.Installing -> UpdateInstall()
                    is UpdateStep.Failed -> UpdateFailed(s.why, onInstall, onLater)
                }
            }
        }
    }
}

/** Tinggi kepala, keterangan, tombol, dan jarak di antaranya. */
private val AROUND_NOTES = 308.dp
