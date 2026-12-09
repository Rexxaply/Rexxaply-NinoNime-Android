package com.ninonime.desktop.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.data.Title
import com.ninonime.desktop.theme.NinoColors

/**
 * Kartu poster desktop: hover/fokus keyboard → membesar sedikit, border + glow tipis, tombol play muncul.
 * `clickable` sudah fokusable: Tab/panah memindahkan fokus, Enter/Spasi membuka.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PosterCard(title: Title, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    val active = hovered || focused
    val scale by animateFloatAsState(if (active) 1.05f else 1f, tween(140))
    val shape = RoundedCornerShape(12.dp)

    Column(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .hoverable(source)
            .clickable(interactionSource = source, indication = null, onClick = onOpen),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                .shadow(if (active) 14.dp else 0.dp, shape, ambientColor = NinoColors.Accent, spotColor = NinoColors.Accent)
                .clip(shape)
                .border(BorderStroke(if (active) 1.5.dp else 0.dp, NinoColors.Accent.copy(alpha = 0.85f)), shape),
        ) {
            PosterArt(title, Modifier.matchParentSize())
            AnimatedVisibility(active, Modifier.align(Alignment.Center), enter = fadeIn(tween(120)), exit = fadeOut(tween(120))) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(NinoColors.Accent), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Putar", tint = Color(0xFF10101A), modifier = Modifier.size(30.dp))
                }
            }
            Text(
                "★ %.1f".format(title.rating), color = NinoColors.Star, style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xAA000000)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
            title.progress?.let { p ->
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x66000000))) {
                    Box(Modifier.fillMaxWidth(p).height(4.dp).background(NinoColors.Accent))
                }
            }
        }
        Text(
            title.name, color = NinoColors.TextPrimary, style = MaterialTheme.typography.bodyMedium, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp),
        )
        Text("${title.category.label} • ${title.year}", color = NinoColors.TextMuted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}
