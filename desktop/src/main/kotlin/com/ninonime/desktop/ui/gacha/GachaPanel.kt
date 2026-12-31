package com.ninonime.desktop.ui.gacha

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.GachaFace
import com.ninonime.app.ui.common.GachaFlow
import com.ninonime.app.ui.common.GachaStage
import com.ninonime.app.ui.common.GachaState
import com.ninonime.app.ui.common.rememberGacha
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.platform.Idle
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.MainButton
import com.ninonime.desktop.ui.common.SectionTitle

/** Isi satu Gacha: judul seksinya, tulisan dan tombolnya, serta cara menggambar sampul [T]. */
internal class GachaKit<T : Any>(
    val title: String, val prompt: String, val play: String, val playIcon: String, val genreTitle: String,
    val keyOf: (T) -> String, val faceOf: (T) -> GachaFace, val pool: () -> List<T>, val draw: suspend (recent: List<String>, want: List<String>) -> T?,
    val genres: suspend () -> List<Pair<String, String>>, val art: @Composable (T, Modifier) -> Unit, val onOpen: (T) -> Unit, val onPlay: (T) -> Unit,
)

/** Seksi Gacha. Jalannya kartu ([GachaFlow]) dan panggungnya ([GachaStage]) sama dengan di HP; di jendela lebar tulisannya di samping panggung. */
@Composable
internal fun <T : Any> GachaPanel(state: GachaState<T>, kit: GachaKit<T>, accent: Color) {
    val m = LocalMetrics.current
    val flow = rememberGacha(state, live = true, still = false, kit.keyOf, { kit.faceOf(it).title }, kit.pool, kit.draw, awake = { Idle.awake() })
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(kit.title, "gacha", accent)
        val shape = RoundedCornerShape((m.radius * 1.3f).dp)
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp).clip(shape).background(Brush.horizontalGradient(listOf(Color(0xFF1D2740), Nn.S1))).border(1.dp, Nn.Line, shape)) {
            // panggungnya ikut membesar di monitor lebar; kartunya selalu 150 x 225 dp di dalam ukurannya sendiri
            val zoom = (m.content / 1250f).coerceIn(.92f, 1.45f); val tall = 330f * zoom; val room = maxWidth.value
            val stage: @Composable (Modifier) -> Unit = { mod ->
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density * zoom, d.fontScale)) {
                    val done = flow.done
                    GachaStage(
                        flow.hand, { flow.clock.floatValue }, flow.faces, kit.art, if (done != null) "Buka ${kit.faceOf(done).title}" else "Kartu tertutup",
                        when { done != null -> ({ kit.onOpen(done) }); state.phase == GachaState.Phase.IDLE -> ({ flow.spin() }); else -> null }, mod,
                    )
                }
            }
            if (room >= 680f) Row(Modifier.fillMaxWidth().height(tall.dp).padding(end = (m.pad * 1.4f).dp), Arrangement.spacedBy((m.pad * .9f).dp), Alignment.CenterVertically) {
                stage(Modifier.width(((room * .44f).coerceIn(330f, 480f * zoom) / zoom).dp).fillMaxHeight())
                Column(Modifier.weight(1f).widthIn(max = 900.dp)) { Words(state, kit, flow, center = false) }
            } else Column(Modifier.fillMaxWidth().padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                stage(Modifier.fillMaxWidth().height(305.dp))
                Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) { Words(state, kit, flow, center = true) }
            }
        }
    }
}

@Composable
private fun <T : Any> ColumnScope.Words(state: GachaState<T>, kit: GachaKit<T>, flow: GachaFlow<T>, center: Boolean) {
    val m = LocalMetrics.current
    val align = if (center) TextAlign.Center else TextAlign.Start
    val done = flow.done
    if (done != null) { Result(kit, kit.faceOf(done), align, flow.fresh, { GachaGenre(state, kit.genreTitle, true, kit.genres) }, { flow.spin() }, { kit.onPlay(done) }); return }
    val busy = state.phase == GachaState.Phase.SPIN
    Text(kit.prompt, fontSize = m.text.sp, lineHeight = (m.text * 1.5f).sp, color = Nn.Soft, textAlign = align)
    Box(Modifier.padding(top = 16.dp)) { GachaGenre(state, kit.genreTitle, !busy, kit.genres) }
    Box(Modifier.padding(top = 16.dp).heightIn(min = m.button.dp), Alignment.CenterStart) {
        if (busy) Text(state.name, fontSize = (m.text * 1.25f).sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
        else MainButton("Acak kartu") { flow.spin() }
    }
    if (state.failed.isNotEmpty()) Text(state.failed, Modifier.padding(top = 12.dp), fontSize = m.small.sp, color = Nn.RedT, textAlign = align)
}

/** Judul, rating, sinopsis, dan tombol hasilnya. [fresh] = kartunya baru terbuka, isinya ikut melompat masuk. */
@Composable
private fun <T : Any> Result(kit: GachaKit<T>, f: GachaFace, align: TextAlign, fresh: Boolean, genre: @Composable () -> Unit, onAgain: () -> Unit, onPlay: () -> Unit) {
    val m = LocalMetrics.current
    val pop = remember(f.title) { Animatable(if (fresh) 0f else 1f) }
    LaunchedEffect(f.title) { pop.animateTo(1f, spring(dampingRatio = .6f, stiffness = 380f)) }
    val enter = Modifier.graphicsLayer { val v = pop.value; alpha = v.coerceIn(0f, 1f); translationY = (1f - v) * 20.dp.toPx() }
    var open by remember(f.title) { mutableStateOf(false) }
    val center = align == TextAlign.Center
    Text(f.title, enter, fontSize = m.h2.sp, lineHeight = (m.h2 * 1.25f).sp, fontWeight = FontWeight.Bold, textAlign = align, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (f.score.isNotEmpty() || f.line.isNotEmpty()) Text(
        buildAnnotatedString {
            if (f.score.isNotEmpty()) withStyle(SpanStyle(color = Nn.Gold, fontWeight = FontWeight.Bold)) { append("★ ${f.score}") }
            if (f.line.isNotEmpty()) append((if (f.score.isNotEmpty()) "  ·  " else "") + f.line)
        }, enter.padding(top = 6.dp), fontSize = m.small.sp, color = Nn.Mu, textAlign = align, maxLines = if (center) 2 else 1, overflow = TextOverflow.Ellipsis,
    )
    // di jendela lebar tinggi panggungnya tetap, jadi sinopsisnya cukup tiga baris; lengkapnya ada di halaman Info
    Text(
        f.synopsis.ifEmpty { "Sinopsisnya belum ada." }, enter.padding(top = 10.dp).clickable(remember { MutableInteractionSource() }, null, enabled = center && f.synopsis.isNotEmpty()) { open = !open },
        fontSize = m.small.sp, lineHeight = (m.small * 1.5f).sp, color = if (f.synopsis.isEmpty()) Nn.Mu else Nn.Soft, textAlign = align, maxLines = if (open) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
    )
    Box(enter.padding(top = 14.dp)) { genre() }
    Row(enter.padding(top = 14.dp), Arrangement.spacedBy(12.dp)) {
        val each = if (center) Modifier.weight(1f) else Modifier
        MainButton(kit.play, each, kit.playIcon, onClick = onPlay)
        GhostButton("Acak lagi", each, "refresh", onClick = onAgain)
    }
}
