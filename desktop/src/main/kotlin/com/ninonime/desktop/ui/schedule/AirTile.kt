package com.ninonime.desktop.ui.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.ScheduleItem
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.common.tilt

@Composable
fun AirTile(i: ScheduleItem, aired: Boolean, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    Row(Modifier.fillMaxWidth().press(src, RoundedCornerShape((m.radius * 1.1f).dp), onClick = onClick).background(if (src.hovered()) Nn.S2 else Nn.S1).padding(8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Box(Modifier.size(58.dp, 87.dp).tilt(RoundedCornerShape(10.dp), 8f).clip(RoundedCornerShape(10.dp))) { Cover(i.anime.cover, null, 58f, Modifier.fillMaxSize()) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(i.anime.title, fontSize = m.small.sp, lineHeight = (m.small * 1.35f).sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val ep = i.nextEpisode?.takeIf { it > 0 }?.let { "Episode $it" }
            val text = listOfNotNull(ep, "Donghua".takeIf { i.anime.category == ContentCategory.DONGHUA }, "sudah tayang".takeIf { aired }).joinToString(", ")
            if (text.isNotEmpty()) Text(text, fontSize = (m.small - .5f).sp, color = if (aired) Nn.RedT else Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
