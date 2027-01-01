package com.ninonime.desktop.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.theme.Jakarta
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.search.SearchQuery
import kotlinx.coroutines.delay

/**
 * Kolom cari di puncak halaman Cari dan Jelajah: melebar saat halamannya dibuka, contohnya mengetik sendiri, dan tepinya mengalir selama dipakai.
 * [examples] = judul contoh; [comics] = kolom milik Jelajah Ninokuu.
 */
@Composable
fun SearchField(examples: List<String>, modifier: Modifier = Modifier, comics: Boolean = false, onImage: (() -> Unit)? = null) {
    val nav = LocalNavigator.current
    val src = remember { MutableInteractionSource() }
    val focus = remember { FocusRequester() }
    val focused by src.collectIsFocusedAsState()
    LaunchedEffect(nav.searchFocus) { delay(60); runCatching { focus.requestFocus() } }
    val grow = remember { Animatable(.35f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, spring(dampingRatio = .78f, stiffness = 210f)) }
    val text = if (comics) Comics.query.q else SearchQuery.text
    val type: (String) -> Unit = { t -> if (comics) Comics.query = Comics.query.copy(q = t.take(60)) else SearchQuery.text = t.take(60) }
    val name = if (comics) "Cari manga, manhwa, atau manhua" else "Cari anime, drama, atau film"
    val hint by typed(listOf(name) + examples.map { "Cari $it" }, text.isEmpty())
    val shape = RoundedCornerShape(27.dp)
    val bg by animateColorAsState(if (focused) Nn.S2 else Nn.S1)
    Box(modifier.fillMaxWidth(), Alignment.Center) {
        Row(
            Modifier.widthIn(max = 760.dp).fillMaxWidth(grow.value.coerceIn(.2f, 1f)).graphicsLayer { alpha = ((grow.value - .35f) * 2.4f).coerceIn(0f, 1f) }.height(54.dp)
                .background(bg, shape).then(if (focused) flowing() else Modifier.border(1.dp, Nn.Line, shape)).padding(start = 20.dp, end = 6.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            Ic("search", size = 20.dp, tint = if (focused) Nn.Gold else Nn.Mu)
            Box(Modifier.weight(1f), Alignment.CenterStart) {
                if (text.isEmpty()) Text(hint, color = Nn.Mu, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicTextField(
                    text, type, Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = name },
                    singleLine = true, interactionSource = src, cursorBrush = SolidColor(Nn.Gold), textStyle = TextStyle(fontFamily = Jakarta, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Nn.Tx),
                )
            }
            if (text.isNotEmpty()) IconBtn("x", "Hapus pencarian", tint = Nn.Mu, size = 42.dp) { type(""); runCatching { focus.requestFocus() } }
            if (onImage != null) IconBtn("image", "Cari dari gambar", tint = Nn.Gold, size = 42.dp, onClick = onImage)
        }
    }
}

/** Tepi merah dan emas yang terus bergerak. Hanya dipasang selama kolomnya dipakai. */
@Composable
private fun flowing(): Modifier {
    val at = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart))
    return Modifier.drawWithContent {
        drawContent()
        val w = 2.dp.toPx(); val from = size.width * 2 * at.value
        drawRoundRect(
            Brush.linearGradient(listOf(Nn.Gold, Nn.Red, Nn.Gold), Offset(from, 0f), Offset(from + size.width * 2, 0f), TileMode.Repeated),
            Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(27.dp.toPx() - w / 2), style = Stroke(w),
        )
    }
}

/** Contoh yang ditulis dan dihapus bergantian. Berhenti selama jendelanya tidak dipakai. */
@Composable
private fun typed(words: List<String>, on: Boolean): State<String> {
    val awake = LocalWindowInfo.current.isWindowFocused
    return produceState(words.first(), words, on && awake) {
        value = words.first()
        if (!on || !awake || words.size < 2) return@produceState
        var i = 0
        while (true) {
            delay(2_300)
            val old = words[i]; i = (i + 1) % words.size; val next = words[i]
            val same = old.commonPrefixWith(next).length
            for (n in old.length downTo same) { value = old.take(n); delay(16) }
            for (n in same..next.length) { value = next.take(n); delay(46) }
        }
    }
}
