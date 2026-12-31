package com.ninonime.app.ui.common

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.GachaLogic
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Yang ditulis di bawah sampul hasil gacha. [score] dan [synopsis] boleh kosong. */
class GachaFace(val title: String, val score: String, val line: String, val synopsis: String)

/** Isi satu Gacha selama aplikasi terbuka: digulir jauh lalu kembali, hasil terakhirnya masih di tempatnya. */
@Stable
class GachaState<T : Any> {
    enum class Phase { IDLE, SPIN, SHOW }

    var phase by mutableStateOf(Phase.IDLE)
    var pick by mutableStateOf<T?>(null)
    var name by mutableStateOf("")
    var failed by mutableStateOf(false)
    /** Hasil yang belum lama keluar, supaya tidak langsung keluar lagi. */
    val recent = ArrayDeque<String>()
    fun note(key: String) { recent.remove(key); recent.addLast(key); while (recent.size > 30) recent.removeFirst() }
}

private val FlipEase = CubicBezierEasing(.45f, .05f, .2f, 1f)
private const val DRAW_MS = 14_000L

/**
 * Gacha untuk yang bingung memilih: kartu "?" digoyang selagi judul-judul lewat di bawahnya, lalu berbalik menjadi sampul dengan rating dan
 * sinopsisnya. [draw] mengundi satu judul dan melengkapi keterangannya; kartunya terus mengacak sampai hasilnya siap. Animasi HP dimatikan =
 * langsung berbalik tanpa goyangan.
 */
@Composable
fun <T : Any> GachaCard(
    state: GachaState<T>, prompt: String, play: String, playIcon: String,
    keyOf: (T) -> String, faceOf: (T) -> GachaFace, names: () -> List<String>, draw: suspend (recent: List<String>) -> T?,
    art: @Composable (T, Modifier) -> Unit, onOpen: (T) -> Unit, onPlay: (T) -> Unit, modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val still = reduceMotion()
    val turn = remember { Animatable(if (state.phase == GachaState.Phase.SHOW) 180f else 0f) }       // 0 = "?", 180 = sampul
    val tilt = remember { Animatable(0f) }
    val burst = remember { Animatable(1f) }
    // hasil undian yang kartunya belum dibalik: sampulnya sudah dimuat di balik kartu
    var next by remember { mutableStateOf<T?>(null) }
    DisposableEffect(state) { onDispose { if (state.phase == GachaState.Phase.SPIN) { state.phase = GachaState.Phase.IDLE; state.pick = null } } }

    fun spin() {
        if (state.phase == GachaState.Phase.SPIN) return
        state.phase = GachaState.Phase.SPIN; state.failed = false; state.name = "Mengacak…"
        scope.launch {
            val got = async {
                try { withTimeoutOrNull(DRAW_MS) { draw(state.recent.toList()) }.also { next = it } } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
            }
            if (turn.value > 0f) { if (still) turn.snapTo(0f) else turn.animateTo(0f, tween(420, easing = FlipEase)) }
            state.pick = null
            val shake = launch {
                if (still) return@launch
                var d = 1f
                while (true) { tilt.animateTo(6f * d, tween(150, easing = FastOutSlowInEasing)); d = -d }
            }
            var i = 0
            while (i < (if (still) 1 else GachaLogic.TURNS) || !got.isCompleted) {
                state.name = GachaLogic.next(names(), state.name) { Random.nextInt(it) }
                delay(if (still) 260L else GachaLogic.pace(i)); i++
            }
            val hit = got.await()
            shake.cancelAndJoin()
            if (hit == null) {
                tilt.animateTo(0f, tween(160)); state.name = ""; state.failed = true; state.phase = GachaState.Phase.IDLE
                return@launch
            }
            state.name = faceOf(hit).title; state.note(keyOf(hit))
            tilt.animateTo(0f, tween(if (still) 0 else 160)); if (!still) delay(420)
            if (still) turn.snapTo(180f) else {
                launch { delay(230); burst.snapTo(0f); burst.animateTo(1f, tween(760, easing = LinearOutSlowInEasing)) }
                turn.animateTo(180f, tween(560, easing = FlipEase))
            }
            state.pick = hit; state.phase = GachaState.Phase.SHOW; next = null
        }
    }

    val shape = RoundedCornerShape(22.dp)
    val glow by animateFloatAsState(when (state.phase) { GachaState.Phase.IDLE -> .16f; GachaState.Phase.SPIN -> .42f; GachaState.Phase.SHOW -> .22f }, tween(500), label = "gachaGlow")
    BoxWithConstraints(modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).animateContentSize(IosSmooth)) {
        val wide = maxWidth >= 560.dp
        val shown = next ?: state.pick
        val card: @Composable (Dp) -> Unit = { w ->
            Box(
                Modifier.width(w).aspectRatio(2f / 3f)
                    .drawBehind {
                        val r = size.height * .95f
                        drawCircle(Brush.radialGradient(listOf(Nn.Red.copy(alpha = glow), Color.Transparent), center, r), r)
                        // percikan saat kartunya terbuka
                        val p = burst.value
                        if (p < 1f) for (k in 0 until 22) {
                            val a = k * 6.2832f / 22f + (k % 3) * .11f
                            val dir = Offset(cos(a), sin(a))
                            val from = size.width * (.62f + .06f * (k % 4)); val go = size.width * (.34f + .1f * (k % 3)) * p
                            val c = center + dir * (from + go)
                            drawLine((if (k % 2 == 0) Nn.Gold else Color.White).copy(alpha = (1f - p) * .9f), c, c + dir * (10.dp.toPx() * (1f - p)), 2.dp.toPx(), StrokeCap.Round)
                        }
                    }
                    .graphicsLayer { rotationZ = tilt.value },
            ) {
                Box(Modifier.fillMaxSize().graphicsLayer { rotationY = turn.value; cameraDistance = 16f * density; alpha = if (turn.value < 90f) 1f else 0f }) { CardBack(state.phase == GachaState.Phase.IDLE, ::spin) }
                if (shown != null) Box(
                    Modifier.fillMaxSize().graphicsLayer { rotationY = turn.value - 180f; cameraDistance = 16f * density; alpha = if (turn.value >= 90f) 1f else 0f }
                        .clip(RoundedCornerShape(14.dp)).background(Nn.S2).border(1.dp, Color.White.copy(alpha = .22f), RoundedCornerShape(14.dp))
                        .clickable(remember { MutableInteractionSource() }, null, enabled = state.phase == GachaState.Phase.SHOW) { state.pick?.let(onOpen) },
                ) { art(shown, Modifier.fillMaxSize()) }
            }
        }
        val body: @Composable (Modifier, Boolean) -> Unit = { m, center ->
            Column(m, horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start) {
                val done = state.pick?.takeIf { state.phase == GachaState.Phase.SHOW }
                if (done != null) Result(faceOf(done), center, play, playIcon, onAgain = ::spin, onPlay = { onPlay(done) })
                else {
                    Text(prompt, color = Nn.Mu, fontSize = 13.sp, lineHeight = 19.sp, textAlign = if (center) TextAlign.Center else TextAlign.Start)
                    if (state.phase == GachaState.Phase.SPIN) Box(Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 52.dp), contentAlignment = if (center) Alignment.Center else Alignment.CenterStart) {
                        Text(state.name, color = Nn.Tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else {
                        if (state.failed) Text("Belum dapat judul. Periksa internet, lalu coba lagi.", color = Nn.RedT, fontSize = 12.5.sp, textAlign = if (center) TextAlign.Center else TextAlign.Start, modifier = Modifier.padding(top = 10.dp))
                        NnButton("Acak", ::spin, Modifier.padding(top = 14.dp).widthIn(max = 360.dp))
                    }
                }
            }
        }
        if (wide) Row(Modifier.padding(horizontal = 34.dp, vertical = 30.dp), Arrangement.spacedBy(34.dp), Alignment.CenterVertically) { card(168.dp); body(Modifier.weight(1f), false) }
        else Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 26.dp, bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) { card(142.dp); body(Modifier.fillMaxWidth().padding(top = 24.dp), true) }
    }
}

/** Punggung kartu: tanda tanya di bingkai ganda. */
@Composable
private fun CardBack(on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier.fillMaxSize().clip(shape).background(Brush.linearGradient(listOf(Color(0xFF232D3F), Color(0xFF121926), Color(0xFF1B2332)))).border(1.dp, Color.White.copy(alpha = .2f), shape)
            .clickable(remember { MutableInteractionSource() }, null, enabled = on, onClick = onClick).semantics { contentDescription = "Kartu tertutup" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().padding(8.dp).border(1.dp, Color.White.copy(alpha = .08f), RoundedCornerShape(9.dp)))
        Text("?", color = Color.White, fontSize = 52.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun Result(f: GachaFace, center: Boolean, play: String, playIcon: String, onAgain: () -> Unit, onPlay: () -> Unit) {
    val align = if (center) TextAlign.Center else TextAlign.Start
    var open by remember(f.title) { mutableStateOf(false) }
    Text(f.title, color = Nn.Tx, fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.ExtraBold, textAlign = align, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    if (f.score.isNotEmpty() || f.line.isNotEmpty()) Text(
        buildAnnotatedString {
            if (f.score.isNotEmpty()) withStyle(SpanStyle(color = Nn.Gold, fontWeight = FontWeight.Bold)) { append("★ ${f.score}") }
            if (f.line.isNotEmpty()) append((if (f.score.isNotEmpty()) "  ·  " else "") + f.line)
        },
        color = Nn.Mu, fontSize = 12.5.sp, lineHeight = 17.sp, textAlign = align, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp),
    )
    Text(
        f.synopsis.ifEmpty { "Sinopsisnya belum ada." }, color = if (f.synopsis.isEmpty()) Nn.Mu else Nn.Soft, fontSize = 13.sp, lineHeight = 19.5.sp, textAlign = align,
        maxLines = if (open) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 12.dp).clickable(remember { MutableInteractionSource() }, null, enabled = f.synopsis.isNotEmpty()) { open = !open },
    )
    Row(Modifier.padding(top = 18.dp).widthIn(max = 420.dp), Arrangement.spacedBy(10.dp)) {
        NnButton("Acak lagi", onAgain, Modifier.weight(1f), primary = false)
        NnButton(play, onPlay, Modifier.weight(1f), icon = playIcon)
    }
}
