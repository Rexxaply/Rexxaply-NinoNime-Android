package com.ninonime.app.ui.komik

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.komik.KomikDownloads
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/**
 * Kapsul unduhan mengambang (khas Ninokuu): muncul halus dari atas, dan meluncur ke atas bilah bawah saat berpindah ke tab lain.
 * [top] = true di layar Detail/Unduh (bilah bawah tersembunyi); false = melayang di atas bilah bawah.
 * Selesai → ikon panah jadi centang hijau + "Selesai · X chapter tersimpan", lalu hilang sendiri.
 */
@Composable
fun DownloadBanner(top: Boolean) {
    // SIMULASI kemajuan hanya di build dev sampai unduhan nyata tersambung (Tahap 2)
    if (BuildConfig.DEV) {
        LaunchedEffect(Unit) { KomikDownloads.simulate() }
        LaunchedEffect(Unit) { KomikDownloads.autoHideDone() }
    }
    val bias by animateFloatAsState(if (top) -1f else 1f, spring(dampingRatio = 0.85f, stiffness = 260f), label = "dlBias")
    val job = KomikDownloads.active
    val note = KomikDownloads.doneNote
    Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 96.dp), contentAlignment = BiasAlignment(0f, bias)) {
        AnimatedVisibility(
            visible = job != null || note != null,
            enter = slideInVertically(spring(stiffness = 300f)) { -it } + fadeIn(),
            exit = slideOutVertically { -it / 2 } + fadeOut(),
        ) {
            val shape = RoundedCornerShape(18.dp)
            val done = job == null
            Column(Modifier.fillMaxWidth().shadow(14.dp, shape).clip(shape).background(Color(0xF2141B27)).border(1.dp, Nn.Line, shape)) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                    if (job != null) KomikCover(job.cover, job.src, job.title, Modifier.size(width = 34.dp, height = 46.dp).clip(RoundedCornerShape(7.dp)).background(Nn.S2))
                    else KomikDownloads.saved.lastOrNull()?.let { KomikCover(it.cover, it.src, it.title, Modifier.size(width = 34.dp, height = 46.dp).clip(RoundedCornerShape(7.dp)).background(Nn.S2)) }
                    Column(Modifier.weight(1f)) {
                        Text(job?.title ?: KomikDownloads.saved.lastOrNull()?.title.orEmpty(), color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (job != null) "Ch. ${job.chapters.getOrNull(job.index).orEmpty()} · ${job.index + 1}/${job.chapters.size} chapter · hal ${job.page}/${job.pageTotal}" else note.orEmpty(),
                            color = Nn.Mu, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (job != null) Text("${(job.percent * 100).toInt()}%", color = Nn.RedT, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(if (done) Nn.Ok.copy(alpha = .22f) else Color(0x33E0242B)), contentAlignment = Alignment.Center) {
                        Icon(KomikIcons.get(if (done) "check" else "download", 2.4f), null, tint = if (done) Nn.Ok else Nn.RedT, modifier = Modifier.size(16.dp))
                    }
                }
                ProgressBar(job?.percent ?: 1f, if (done) Nn.Ok else Nn.Red, Modifier.padding(horizontal = 12.dp).padding(bottom = 10.dp))
            }
        }
    }
}
