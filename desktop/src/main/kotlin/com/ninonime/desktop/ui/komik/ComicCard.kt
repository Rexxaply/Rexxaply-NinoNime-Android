package com.ninonime.desktop.ui.komik

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.desktop.komik.ComicFetch
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Badge
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.common.tilt

/** Sampul komik dengan jenisnya, judul, dan sumber atau skornya. */
@Composable
internal fun ComicCard(c: KomikItem, width: Float, modifier: Modifier = Modifier, showSource: Boolean = false, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(m.radius.dp)
    Column(modifier.fillMaxWidth().press(src, shape, onClick = onClick), Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).tilt(shape)) {
            Cover(remember(c) { ComicFetch.cover(c.src, c.cover) }, null, width, Modifier.fillMaxSize())
            if (c.type.isNotEmpty()) TypeTag(c.type, Modifier.align(Alignment.TopStart))
            val score = scoreOf(c.score)
            if (score.isNotEmpty()) Badge(score, Modifier.align(Alignment.TopEnd).padding(7.dp))
        }
        Text(c.title, Modifier.padding(horizontal = 2.dp), fontSize = m.small.sp, lineHeight = (m.small * 1.35f).sp, fontWeight = FontWeight.Bold, color = if (src.hovered()) Nn.RedT else Nn.Tx, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
        if (showSource) Text(Comics.sourceName(c.src), Modifier.padding(horizontal = 2.dp), fontSize = (m.small - 1).sp, color = Nn.Mu, maxLines = 1)
    }
}

/** Jenis komik dengan warnanya sendiri, menempel di sudut seperti pita pembatas buku. */
@Composable
internal fun TypeTag(type: String, modifier: Modifier = Modifier) {
    val color = when (type.lowercase()) { "manhwa" -> Color(0xFF3B82F6); "manhua" -> Color(0xFF0F9F8F); else -> Nn.Red }
    Text(Comics.typeName(type), modifier.background(color, RoundedCornerShape(bottomEnd = 10.dp)).padding(horizontal = 10.dp, vertical = 4.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
}

/** "7,8"; sumber yang menilai dari 100 disamakan ke 10. */
internal fun scoreOf(s: String): String {
    val v = s.replace(',', '.').toDoubleOrNull()?.let { if (it > 10) it / 10 else it } ?: return ""
    return if (v <= 0) "" else String.format(java.util.Locale.US, "%.1f", v).replace('.', ',')
}

/** "Chapter 12", atau tulisan aslinya bila bukan angka (mis. "Prolog"). */
internal fun chapterName(ch: String): String = if (ch.isEmpty() || ch == "-") "Chapter" else if (ch.first().isDigit()) "Chapter $ch" else ch
