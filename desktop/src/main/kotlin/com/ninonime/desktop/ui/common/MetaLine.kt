package com.ninonime.desktop.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.fmtScore
import com.ninonime.app.data.statusName
import com.ninonime.desktop.layout.LocalMetrics

/** Keterangan singkat: skor, jenis, status, jumlah episode, tahun, genre. Yang tidak diketahui dilewati. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MetaLine(a: Anime, size: Float, modifier: Modifier = Modifier) = FlowRow(
    modifier, horizontalArrangement = Arrangement.spacedBy(16.dp, if (LocalMetrics.current.compact) Alignment.CenterHorizontally else Alignment.Start), verticalArrangement = Arrangement.spacedBy(4.dp),
) { metaOf(a).forEach { Text(it, fontSize = size.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDDE2EA), maxLines = 1) } }

internal fun metaOf(a: Anime): List<String> = listOfNotNull(
    fmtScore(a.score).takeIf { it.isNotEmpty() }?.let { "Skor $it" },
    a.type.takeIf { it.isNotBlank() },
    statusName(a).takeIf { it.isNotBlank() },
    a.eps?.takeIf { it > 0 && a.category != ContentCategory.DRAMA }?.let { "$it episode" },
    a.year?.takeIf { it > 0 }?.toString(),
    a.genres.take(3).joinToString(", ").takeIf { it.isNotBlank() },
)
