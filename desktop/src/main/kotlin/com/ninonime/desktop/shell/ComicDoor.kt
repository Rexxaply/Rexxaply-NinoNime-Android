package com.ninonime.desktop.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.theme.Art
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Pintu ke Ninokuu di menu samping, di antara menu utama dan pintasan. Diklik lagi = kembali ke NinoNime di halaman semula. */
@Composable
fun ComicDoor(open: () -> Float) {
    val nav = LocalNavigator.current
    val src = remember { MutableInteractionSource() }
    val on = nav.place == Route.Comics
    val over = src.hovered()
    val bg by animateColorAsState(if (on) Color(0xFF2A1A1F) else if (over) Nn.S2 else Nn.S1)
    val edge by animateColorAsState(if (on) Nn.Red else if (over) Nn.Gold.copy(alpha = .6f) else Nn.Line)
    val lean by animateFloatAsState(if (over) -6f else 0f, spring(dampingRatio = .4f, stiffness = 300f))
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().height(58.dp).semantics { contentDescription = "Ninokuu, baca komik"; selected = on }.press(src, shape, onClick = nav::swap).background(bg).border(1.dp, edge, shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(48.dp), Alignment.Center) { Image(Art.comics, null, Modifier.size(31.dp).graphicsLayer { rotationZ = lean }, filterQuality = FilterQuality.High) }
        Column(Modifier.wrapContentWidth(Alignment.Start, unbounded = true).graphicsLayer { alpha = open(); translationX = (1 - open()) * -14.dp.toPx() }.padding(start = 6.dp)) {
            Text("Ninokuu", fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            Text(if (nav.inComics) "Kembali ke NinoNime" else "Baca komik (Ctrl+B)", fontSize = 11.5.sp, color = Nn.Mu, maxLines = 1, softWrap = false)
        }
    }
}

/** Versi jendela sempit, di bilah atas. */
@Composable
fun ComicDoorSmall() {
    val nav = LocalNavigator.current
    val src = remember { MutableInteractionSource() }
    Box(Modifier.size(44.dp).semantics { contentDescription = "Ninokuu, baca komik" }.press(src, CircleShape, onClick = nav::swap).background(if (nav.inComics) Nn.Red.copy(alpha = .25f) else if (src.hovered()) Nn.S2 else Color.Transparent), Alignment.Center) {
        Image(Art.comics, null, Modifier.size(26.dp), filterQuality = FilterQuality.High)
    }
}
