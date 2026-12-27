package com.ninonime.desktop.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpCode
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.player.Phase
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.MainButton
import com.ninonime.desktop.ui.common.SoftBackdrop
import com.ninonime.desktop.ui.common.coverOf

/** Pengganti video selama belum ada gambar: menunggu, gagal, atau selesai. Latarnya sampul buram judul itu. */
@Composable
fun BoxScope.StageView(v: PlayerView, on: PlayerEvents) {
    val m = LocalMetrics.current
    SoftBackdrop(coverOf(v.anime), Modifier.fillMaxSize())
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Nn.Bg.copy(alpha = .78f), Nn.Bg.copy(alpha = .60f), Nn.Bg.copy(alpha = .90f)))))
    IconBtn("back", "Kembali", Modifier.align(Alignment.TopStart).padding(16.dp), onClick = on::back)
    AnimatedContent(v.phase, Modifier.align(Alignment.Center), contentAlignment = Alignment.Center, contentKey = { it::class }) { p ->
        Column(Modifier.padding(24.dp).widthIn(max = 560.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            if (p is Phase.Preparing || p is Phase.Idle) CircularProgressIndicator(Modifier.padding(bottom = 8.dp).size(46.dp), Nn.Red, 4.dp, Nn.Tx.copy(alpha = .12f))
            Text(v.anime.title, fontSize = (m.h2 * 1.2f).sp, lineHeight = (m.h2 * 1.55f).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (v.episode > 0 && !v.eps.single) Text(EpCode.label(v.anime.category, v.episode), fontSize = m.text.sp, fontWeight = FontWeight.Bold, color = Nn.Gold)
            when (p) {
                is Phase.Preparing -> Note(p.note)
                is Phase.Failed -> {
                    Note(p.why)
                    val canBatch = v.anime.category != ContentCategory.MATURE && v.anime.category != ContentCategory.DRAMA
                    Choices {
                        MainButton("Coba lagi", icon = "refresh", onClick = on::retry)
                        if (canBatch) GhostButton("Unduh Batch", icon = "down", onClick = on::downloadBatch)
                    }
                }
                Phase.Finished -> Choices {
                    v.next?.let { n -> MainButton("Tonton " + EpCode.label(v.anime.category, n).replace("Episode", "episode"), icon = "play") { on.episode(n) } }
                    GhostButton("Putar ulang", icon = "refresh", onClick = on::replay)
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun Note(text: String) = Text(text, fontSize = LocalMetrics.current.text.sp, lineHeight = (LocalMetrics.current.text * 1.5f).sp, color = Nn.Soft, textAlign = TextAlign.Center)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choices(buttons: @Composable () -> Unit) = FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(10.dp)) { buttons() }
