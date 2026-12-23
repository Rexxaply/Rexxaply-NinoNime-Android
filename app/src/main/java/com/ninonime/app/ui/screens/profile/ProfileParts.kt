package com.ninonime.app.ui.screens.profile

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.theme.NnIcons

internal val PanelShape = RoundedCornerShape(18.dp)

/** Lembar tembus pandang di atas warna kartu. */
@Composable
internal fun Panel(title: String? = null, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val k = LocalProfileSkin.current
    Column(modifier.fillMaxWidth().clip(PanelShape).background(k.panel).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (title != null) Caption(title)
        content()
    }
}

@Composable
internal fun Caption(text: String, modifier: Modifier = Modifier) = Text(text, modifier, color = LocalProfileSkin.current.soft, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)

/** Judul kecil dengan isinya, tanpa lembar (Bio, Gabung sejak). */
@Composable
internal fun Entry(title: String, content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(5.dp)) { Caption(title); content() }

@Composable
internal fun Quiet(text: String) = Text(text, Modifier.fillMaxWidth().padding(vertical = 22.dp), color = LocalProfileSkin.current.mute, fontSize = 13.5.sp, textAlign = TextAlign.Center)

/** Tombol lebar; [main] = berwarna, selain itu tembus pandang. Mengecil sedikit saat ditekan. */
@Composable
internal fun WideButton(text: String, modifier: Modifier = Modifier, main: Boolean = false, icon: @Composable (Color) -> Unit, onClick: () -> Unit) {
    val k = LocalProfileSkin.current
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (down) .965f else 1f, spring(dampingRatio = .6f, stiffness = 700f), label = "press")
    val on = if (main) k.onButton else k.text
    Row(
        modifier.graphicsLayer { scaleX = s; scaleY = s }.height(44.dp).clip(RoundedCornerShape(12.dp)).background(if (main) k.button else k.panel).clickable(src, null, onClick = onClick).padding(horizontal = 12.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        icon(on)
        Text(text, color = on, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Tombol ikon di atas banner; gelap supaya terbaca di gambar apa pun. */
@Composable
internal fun BannerButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit, icon: @Composable () -> Unit) =
    Box(modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x8C0A0C12)).clickable(onClick = onClick).semantics { contentDescription = label }, Alignment.Center) { icon() }

/** Tiga titik yang tersambung. */
@Composable
internal fun ShareIcon(color: Color, size: Dp = 17.dp) = Canvas(Modifier.size(size)) {
    val w = this.size.width; val r = w * .14f; val sw = w * .085f
    val a = Offset(w * .78f, w * .19f); val b = Offset(w * .21f, w * .5f); val c = Offset(w * .78f, w * .81f)
    drawLine(color, b, a, sw); drawLine(color, b, c, sw)
    for (p in listOf(a, b, c)) drawCircle(color, r, p)
}

@Composable
internal fun Ic(name: String, color: Color, size: Dp = 18.dp, label: String? = null) = Icon(NnIcons.get(name, 2.1f), label, Modifier.size(size), tint = color)

@Composable
internal fun Chip(text: String, onClick: (() -> Unit)? = null, color: Color? = null) {
    val k = LocalProfileSkin.current
    Text(text, Modifier.clip(RoundedCornerShape(9.dp)).background(k.panel).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 10.dp, vertical = 5.dp),
        color = color ?: k.text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
}

/** Tab bergaris bawah; garisnya meluncur dengan pegas ke tab yang dipilih. */
@Composable
internal fun LineTabs(labels: List<String>, now: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val k = LocalProfileSkin.current
    val at by animateFloatAsState(now.toFloat(), spring(dampingRatio = .72f, stiffness = 420f), label = "tab")
    Row(modifier.fillMaxWidth().drawBehind {
        val h = 1.dp.toPx(); val t = 3.dp.toPx(); val w = size.width / labels.size
        drawRect(k.line, Offset(0f, size.height - h), Size(size.width, h))
        drawRoundRect(k.tint, Offset(at * w, size.height - t), Size(w, t), CornerRadius(t / 2))
    }) {
        labels.forEachIndexed { i, t ->
            Text(
                t, Modifier.weight(1f).clickable(remember { MutableInteractionSource() }, null) { onPick(i) }.semantics { selected = i == now }.padding(vertical = 13.dp),
                color = if (i == now) k.text else k.mute, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Pilihan kecil di dalam satu tab. */
@Composable
internal fun PickRow(items: List<ProfileList>, now: ProfileList, onPick: (ProfileList) -> Unit) {
    val k = LocalProfileSkin.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (x in items) {
            val on = x == now
            Text(x.label, Modifier.clip(RoundedCornerShape(11.dp)).background(if (on) k.button else k.panel).clickable { onPick(x) }.padding(horizontal = 14.dp, vertical = 9.dp),
                color = if (on) k.onButton else k.soft, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}
