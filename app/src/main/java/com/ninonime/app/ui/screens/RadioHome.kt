package com.ninonime.app.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Radio
import com.ninonime.app.data.RadioStation
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.common.LocalPageTone
import com.ninonime.app.ui.common.reduceMotion
import com.ninonime.app.ui.player.RadioHost
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

private val COVER = 108.dp
private val PEEK = 46.dp
private val CELL = 92.dp

/**
 * Kartu Radio anime di Beranda: piringan hitam keluar dari balik sampul dan berputar selama lagunya jalan, warna kartunya mengikuti sampul,
 * dan stasiunnya dipilih langsung di skala radio. Ketuk kartunya untuk membuka layar Radio.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun RadioHomeSection() = Column(Modifier.padding(top = 26.dp)) {
    val ctx = LocalContext.current; val go = LocalOpenTab.current; val (hasMine, first) = rememberFirst()
    val s = RadioHost.now
    // belum ada lagu: sampul anime terakhir yang ditonton, supaya kartunya tidak kosong
    val a = remember(s?.id) { s?.asAnime() ?: Radio.mine().firstOrNull() }
    val tone = rememberPageTone(a); val shape = RoundedCornerShape(24.dp)
    Text("Radio Anime", style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp, lineHeight = 28.sp))
    Text("Lagu opening dan ending, tetap jalan saat layar mati", style = MaterialTheme.typography.bodySmall, color = Nn.Mu, modifier = Modifier.padding(bottom = 12.dp))
    CompositionLocalProvider(LocalPageTone provides tone) {
        Box(Modifier.fillMaxWidth().clip(shape).background(tone.card).border(1.dp, tone.line, shape).clickable { go("radio") }) {
            Crossfade(a, Modifier.matchParentSize(), animationSpec = tween(900), label = "latarRadio") { if (it != null) Backdrop(it, Modifier.fillMaxSize().clipToBounds()) }
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to tone.back.copy(alpha = .58f), .55f to tone.back.copy(alpha = .84f), 1f to tone.back.copy(alpha = .97f))))
            Column(Modifier.padding(top = 16.dp, bottom = 10.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Record(s?.cover ?: a?.cover.orEmpty(), s?.anime ?: a?.title.orEmpty())
                    Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
                        Text(
                            s?.use ?: "Siap diputar", fontSize = 11.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, color = tone.mark, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            s?.title ?: "Lagu anime tanpa henti", fontSize = 17.5.sp, lineHeight = 22.sp, fontWeight = FontWeight.ExtraBold,
                            color = Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            RadioHost.error ?: s?.anime ?: "Pilih stasiun di bawah", fontSize = 12.sp, lineHeight = 16.sp, color = if (RadioHost.error != null) Nn.RedT else Nn.Soft,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (s == null) Row(
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 2.dp).fillMaxWidth().height(50.dp).clip(CircleShape).background(tone.button).clickable { RadioHost.toggle(ctx, first) },
                    Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
                ) {
                    if (RadioHost.loading) CircularProgressIndicator(Modifier.size(19.dp), color = tone.onButton, strokeWidth = 2.5.dp) else Icon(NnIcons.get("play", 2f), null, Modifier.size(19.dp), tone.onButton)
                    Text(if (RadioHost.loading) "Mencari lagu" else "Putar sekarang", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = tone.onButton)
                } else Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 10.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(30.dp), Alignment.CenterStart) { if (RadioHost.playing) EqualizerBars(true, RadioHost.tap, width = 58.dp, height = 28.dp, color = tone.mark) }
                    val liked = Radio.liked(s)
                    HomeTool(if (liked) "heartF" else "heart", if (liked) "Batal suka" else "Suka lagu ini", if (liked) Nn.RedT else Nn.Tx) { Radio.toggleLike(s) }
                    RadioPlay(54.dp, tone.button, tone.onButton) { RadioHost.toggle(ctx, first) }
                    HomeTool("skipN", "Lagu berikutnya", Nn.Tx) { RadioHost.next() }
                }
                Dial(Radio.stations(hasMine), RadioHost.station ?: first) { RadioHost.tune(ctx, it) }
            }
        }
    }
}

@Composable
private fun HomeTool(icon: String, label: String, tint: Color, onClick: () -> Unit) =
    Box(Modifier.size(46.dp).clip(CircleShape).clickable(onClick = onClick), Alignment.Center) { Icon(NnIcons.get(icon, 2f), label, Modifier.size(22.dp), tint) }

/** Sampul dengan piringan hitam di baliknya: keluar dan berputar pelan saat lagunya jalan, masuk lagi saat dijeda. */
@Composable
private fun Record(cover: String, title: String) {
    val on = RadioHost.playing; val still = reduceMotion(); val shape = RoundedCornerShape(16.dp)
    val out = animateFloatAsState(if (on) 1f else .34f, tween(900, easing = FastOutSlowInEasing), label = "piringan")
    var angle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(on, still) {
        if (!on || still) return@LaunchedEffect
        var last = 0L
        while (true) withFrameNanos { t -> if (last != 0L) angle = (angle + (t - last) / 1e9f * 40f) % 360f; last = t }      // satu putaran 9 detik
    }
    Box(Modifier.size(COVER + PEEK, COVER)) {
        Canvas(Modifier.size(COVER - 6.dp).align(Alignment.CenterStart).graphicsLayer { translationX = (PEEK + 2.dp).toPx() * out.value; rotationZ = angle }) {
            val r = size.minDimension / 2
            drawCircle(Color(0xFF0A0B0F), r)
            for (i in 0..6) drawCircle(Color.White.copy(alpha = if (i % 3 == 0) .11f else .055f), r * (.95f - i * .075f), style = Stroke(1f))
            // kilau piringan: dua pasang pantulan, jadi putarannya kelihatan
            drawCircle(
                Brush.sweepGradient(
                    0f to Color.Transparent, .08f to Color.White.copy(alpha = .20f), .16f to Color.Transparent, .34f to Color.Transparent, .42f to Color.White.copy(alpha = .07f), .5f to Color.Transparent,
                    .58f to Color.White.copy(alpha = .20f), .66f to Color.Transparent, .84f to Color.Transparent, .92f to Color.White.copy(alpha = .07f), 1f to Color.Transparent,
                ), r,
            )
            drawCircle(Color.White.copy(alpha = .16f), r - .5f, style = Stroke(1f))
        }
        Box(Modifier.size(COVER).shadow(14.dp, shape, ambientColor = Color.Black, spotColor = Color.Black).clip(shape).background(LocalPageTone.current.soft).border(1.dp, Color(0x1FFFFFFF), shape), Alignment.Center) {
            if (cover.isEmpty()) Icon(NnIcons.get("radio", 1.8f), null, Modifier.size(38.dp), Nn.Mu)
            else Crossfade(cover, animationSpec = tween(600), label = "sampulRadio") { CoverImage(it, title, Modifier.fillMaxSize()) }
        }
    }
}

/** Skala radio: garis-garis gelombang dengan nama stasiun di atasnya. Jarum merahnya bergeser pelan ke stasiun yang dipilih. */
@Composable
private fun Dial(list: List<RadioStation>, on: RadioStation, onPick: (RadioStation) -> Unit) {
    val scroll = rememberScrollState(); val d = LocalDensity.current
    val at = list.indexOf(on).coerceAtLeast(0)
    val needle = animateFloatAsState(at + .5f, tween(900, easing = FastOutSlowInEasing), label = "jarum")
    val cell = with(d) { CELL.toPx() }; val pad = with(d) { 8.dp.toPx() }
    LaunchedEffect(at, scroll.maxValue) { if (scroll.maxValue in 1 until Int.MAX_VALUE) scroll.animateScrollTo((pad + cell * (at + .5f) - scroll.viewportSize / 2f).toInt().coerceIn(0, scroll.maxValue), tween(900, easing = FastOutSlowInEasing)) }
    Box(
        Modifier.fillMaxWidth().padding(top = 8.dp).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            drawRect(Brush.horizontalGradient(0f to Color.Transparent, .07f to Color.Black, .93f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)      // kedua ujungnya memudar
        },
    ) {
        Row(
            Modifier.horizontalScroll(scroll).padding(horizontal = 8.dp).drawBehind {
                val n = list.size * 10; val step = size.width / n; val base = size.height - 8.dp.toPx(); val w = 1.5.dp.toPx()
                for (i in 0..n) {
                    val x = i * step; val big = i % 10 == 5
                    drawLine(Color.White.copy(alpha = if (big) .55f else .2f), Offset(x, base - (if (big) 14.dp else 8.dp).toPx()), Offset(x, base), w)
                }
                val x = needle.value * cell
                drawRoundRect(Nn.RedT.copy(alpha = .22f), Offset(x - 5.dp.toPx(), base - 21.dp.toPx()), Size(10.dp.toPx(), 24.dp.toPx()), CornerRadius(5.dp.toPx()))
                drawRoundRect(Nn.RedT, Offset(x - 1.5.dp.toPx(), base - 21.dp.toPx()), Size(3.dp.toPx(), 24.dp.toPx()), CornerRadius(2.dp.toPx()))
            },
        ) {
            list.forEach { st ->
                Box(Modifier.width(CELL).height(62.dp).clip(RoundedCornerShape(12.dp)).clickable { onPick(st) }, Alignment.TopCenter) {
                    Text(
                        st.label, fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = if (st == on) FontWeight.Bold else FontWeight.Medium, color = if (st == on) Nn.Tx else Nn.Soft,
                        textAlign = TextAlign.Center, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
        }
    }
}
