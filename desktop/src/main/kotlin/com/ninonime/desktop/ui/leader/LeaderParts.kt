package com.ninonime.desktop.ui.leader

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Cosmetics
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.Leader
import com.ninonime.app.data.LeaderBoard
import com.ninonime.app.data.LeaderPeriod
import com.ninonime.app.data.Supa
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

internal val Teal = Color(0xFF3DD6EE)
internal val TealText = Color(0xFFA5F0FF)

/** Emas, perak, perunggu. */
internal fun medal(rank: Int) = when (rank) { 1 -> Color(0xFFF2B33D); 2 -> Color(0xFFC9D2E3); else -> Color(0xFFD9904A) }

/** Dekorasi yang dipakai semua yang tampil, diminta sekali untuk seluruh daftar. */
@Composable
internal fun rememberWorn(board: LeaderBoard?): Map<String, Equipped> {
    val uids = remember(board) { (board?.items.orEmpty() + listOfNotNull(board?.me)).map { it.uid }.distinct() }
    fun known() = uids.mapNotNull { u -> Cosmetics.peek(u)?.let { u to it } }.toMap()
    // yang sudah diketahui tetap dipakai selagi sisanya diminta, supaya nameplate tidak berkedip saat periodenya diganti
    val worn by produceState(known(), uids) { if (uids.isNotEmpty()) { value = value + known(); value = value + Cosmetics.equippedMany(uids) } }
    return worn
}

/** Papan yang sedang tampil. [waiting] = masih papan periode sebelumnya, yang diminta sedang dimuat. */
internal class ShownBoard(val board: LeaderBoard?, val waiting: Boolean)

/** Selama papan [period] dimuat, papan sebelumnya tetap tampil. Kalau dikosongkan dulu, kartunya menyusut dan seluruh halaman melompat. */
@Composable
internal fun rememberBoard(period: LeaderPeriod): ShownBoard {
    val last = remember(Supa.session?.userId) { arrayOfNulls<LeaderBoard>(1) }
    val now = Leader.boards[period]
    if (now != null) last[0] = now
    return if (now != null || Leader.failed) ShownBoard(now, false) else ShownBoard(last[0], last[0] != null)
}

/** Isi papan berganti dengan memudar, dan meredup selagi menunggu. */
@Composable
internal fun BoardSwap(board: LeaderBoard?, waiting: Boolean, modifier: Modifier = Modifier, content: @Composable (LeaderBoard?) -> Unit) {
    val glow by animateFloatAsState(if (waiting) .5f else 1f, tween(180))
    AnimatedContent(board, modifier.graphicsLayer { alpha = glow }, { fadeIn(tween(240, 60)) togetherWith fadeOut(tween(160)) using SizeTransform(clip = false) }, label = "papan") { content(it) }
}

/** Pilihan periode dengan penanda yang meluncur. [tint] = warna penandanya. */
@Composable
internal fun PeriodSwitch(labels: List<String>, now: Int, each: Dp, modifier: Modifier = Modifier, tint: Color = Teal, onPick: (Int) -> Unit) {
    val at by animateFloatAsState(now.toFloat(), spring(dampingRatio = .74f, stiffness = 420f))
    Row(modifier.height(38.dp).background(Color.Black.copy(alpha = .28f), CircleShape).padding(3.dp).drawBehind { drawRoundRect(tint, Offset(at * each.toPx(), 0f), Size(each.toPx(), size.height), CornerRadius(size.height / 2)) }) {
        labels.forEachIndexed { i, t ->
            val src = remember { MutableInteractionSource() }
            val ink by animateColorAsState(if (i == now) Color(0xFF062B36) else if (src.hovered()) Color.White else Color(0xFF8FB9C4))
            Box(Modifier.width(each).fillMaxHeight().semantics { selected = i == now }.press(src, CircleShape) { onPick(i) }, Alignment.Center) { Text(t, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, softWrap = false) }
        }
    }
}

@Composable
internal fun Verified(size: Int) = Box(Modifier.size(size.dp).background(Color(0xFF0A84FF), CircleShape), Alignment.Center) { Ic("check", "Terverifikasi", (size * .62f).dp, Color.White) }

/** Mahkota, bentuk yang sama dengan di HP. */
@Composable
internal fun Crown(width: Dp, modifier: Modifier = Modifier) = Canvas(modifier.size(width, width * .78f)) {
    val w = size.width; val h = size.height
    val body = Path().apply {
        listOf(.06f to .88f, .02f to .30f, .26f to .56f, .38f to .10f, .50f to .50f, .62f to .10f, .74f to .56f, .98f to .30f, .94f to .88f).forEachIndexed { i, (x, y) -> if (i == 0) moveTo(w * x, h * y) else lineTo(w * x, h * y) }
        close()
    }
    drawPath(body, Brush.verticalGradient(listOf(Color(0xFFFFE08A), Color(0xFFF2B33D), Color(0xFFB9791B))))
    drawPath(body, Color(0xFF7A4B0C), style = Stroke(w * .03f))
    drawRoundRect(Color(0xFF8A560F), Offset(w * .06f, h * .80f), Size(w * .88f, h * .16f), CornerRadius(w * .04f))
    for ((x, y, c) in listOf(Triple(.05f, .30f, Color(0xFFFF6B70)), Triple(.38f, .12f, Color(0xFF6FD0FF)), Triple(.62f, .12f, Color(0xFF6FD0FF)), Triple(.95f, .30f, Color(0xFFFF6B70)))) drawCircle(c, w * .055f, Offset(w * x, h * y))
    drawCircle(Color(0xFF5DD39E), w * .06f, Offset(w * .5f, h * .66f))
}
