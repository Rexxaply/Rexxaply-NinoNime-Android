package com.ninonime.desktop.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn

/**
 * Video dengan panel episode dan server: berdampingan di jendela lebar, bertumpuk di jendela sesempit HP. [video] = permukaan mpv; selama belum
 * ada gambar ia disusutkan satu titik supaya layar tunggu terlihat (permukaannya tidak boleh dilepas, mpv menggambar di sana).
 */
@Composable
fun PlayerContent(v: PlayerView, panel: Boolean, on: PlayerEvents, video: @Composable (Modifier) -> Unit) {
    val m = LocalMetrics.current
    val now by rememberUpdatedState(v)
    val stage = remember(on, video) {
        movableContentOf { modifier: Modifier ->
            Box(modifier.background(Color.Black)) {
                if (!now.phase.showsVideo) StageView(now, on)
                video(if (now.phase.showsVideo) Modifier.fillMaxSize() else Modifier.size(1.dp))
            }
        }
    }
    if (m.width < 760) Column(Modifier.fillMaxSize().background(Nn.Bg)) {
        val high = if (panel) minOf(m.width * 9 / 16, m.height * .55f) else m.height
        stage(Modifier.fillMaxWidth().height(high.dp))
        if (panel) SidePanel(v, on, Modifier.fillMaxWidth().weight(1f))
    } else {
        val full = (m.width * .25f).coerceIn(300f, 460f)
        val w by animateFloatAsState(if (panel) full else 0f, spring(dampingRatio = .9f, stiffness = 420f))
        Row(Modifier.fillMaxSize().background(Nn.Bg)) {
            stage(Modifier.weight(1f).fillMaxHeight())
            // lebarnya tetap selama digeser supaya isinya tidak disusun ulang tiap bingkai
            Box(Modifier.width(w.dp).fillMaxHeight().clipToBounds(), Alignment.CenterStart) { if (w > 1f) SidePanel(v, on, Modifier.requiredWidth(full.dp).fillMaxHeight()) }
        }
    }
}
