package com.ninonime.app.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/* Perayaan tamat dan ulang tahun karakter. Berkas ini juga dipakai PC (bersama.txt), jadi tidak boleh memakai apa pun yang hanya ada di Android. */

private val Gold = Color(0xFFF2B33D)
private val Soft = Color(0xFFC9D0DC)
private val Ink = Color(0xFF14100A)
private val PINKS = listOf(Color(0xFFFFB3CF), Color(0xFFFF9CC2), Color(0xFFFFD3E2), Color(0xFFFFE9F1))

private class Petal(r: Random) {
    val x = r.nextFloat(); val from = r.nextFloat(); val fall = .045f + r.nextFloat() * .05f; val sway = .012f + r.nextFloat() * .03f
    val beat = .25f + r.nextFloat() * .35f; val turn = (if (r.nextBoolean()) 1 else -1) * (14f + r.nextFloat() * 34f); val size = 9f + r.nextFloat() * 9f
    val color = PINKS[r.nextInt(PINKS.size)]; val glow = .4f + r.nextFloat() * .5f
}

/** Kelopak sakura yang jatuh pelan. Letak dan geraknya diacak tiap kali muncul. [still] = diam di tempatnya. */
@Composable
internal fun Petals(still: Boolean, modifier: Modifier = Modifier, count: Int = 30) {
    val all = remember { Random(System.nanoTime()).let { r -> List(count) { Petal(r) } } }
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(still) { if (!still) { var start = 0L; while (true) withFrameNanos { if (start == 0L) start = it; time.floatValue = (it - start) / 1_000_000_000f } } }
    val leaf = remember { Path() }
    Canvas(modifier) {
        val t = time.floatValue
        for (p in all) {
            val y = (p.from + t * p.fall) % 1.1f - .05f; val x = p.x + p.sway * sin((t * p.beat + p.from) * 2 * PI).toFloat()
            val s = p.size.dp.toPx()
            // di belakang tulisan kelopaknya lebih samar, supaya tulisannya tetap terbaca
            val quiet = if (y in .42f..0.86f && x in .12f..0.88f) .35f else 1f
            leaf.reset(); leaf.moveTo(-s / 2, 0f); leaf.quadraticTo(0f, -s * .55f, s / 2, 0f); leaf.quadraticTo(0f, s * .42f, -s / 2, 0f); leaf.close()
            withTransform({ translate(x * size.width, y * size.height); rotate(p.from * 360f + t * p.turn, Offset.Zero) }) { drawPath(leaf, p.color, alpha = p.glow * quiet) }
        }
    }
}

/**
 * Layar perayaan saat sebuah judul ditamatkan. [cover] dan [mascot] digambar masing-masing aplikasi karena pemuat gambarnya berbeda.
 * [onShare] null = judulnya tidak bisa dibagikan.
 */
@Composable
internal fun FinishView(title: String, line: String, still: Boolean, onShare: (() -> Unit)?, onInfo: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier, cover: @Composable () -> Unit, mascot: @Composable () -> Unit) {
    val back = remember { Animatable(if (still) 1f else 0f) }; val card = remember { Animatable(if (still) 1f else 0f) }; val pal = remember { Animatable(if (still) 1f else 0f) }; val text = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { back.animateTo(1f, tween(450)) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(120); card.animateTo(1f, spring(dampingRatio = .78f, stiffness = Spring.StiffnessVeryLow)) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(620); pal.animateTo(1f, spring(dampingRatio = .55f, stiffness = Spring.StiffnessLow)) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(480); text.animateTo(1f, tween(700, easing = CubicBezierEasing(.22f, 1f, .36f, 1f))) }
    Box(
        modifier.fillMaxSize().graphicsLayer { alpha = back.value }.background(Color(0xFF0B1018)).background(Brush.radialGradient(listOf(Color(0xFF5A2342), Color(0xFF2A1628), Color(0x000B1018)), radius = 1500f))
            .clickable(remember { MutableInteractionSource() }, null) {},
        contentAlignment = Alignment.Center,
    ) {
        Petals(still, Modifier.fillMaxSize())
        Column(Modifier.widthIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.padding(bottom = 26.dp)) {
                Box(Modifier.graphicsLayer { val k = card.value; scaleX = .82f + .18f * k; scaleY = scaleX; translationY = (1 - k) * 60.dp.toPx(); alpha = k.coerceIn(0f, 1f) }.size(158.dp, 226.dp).shadow(28.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).background(Color(0xFF1C2533))) { cover() }
                Box(Modifier.align(Alignment.BottomEnd).offset(x = 62.dp, y = 14.dp).size(132.dp).graphicsLayer { val k = pal.value; scaleX = .5f + .5f * k; scaleY = scaleX; rotationZ = (1 - k) * 14f; alpha = k.coerceIn(0f, 1f) }) { mascot() }
            }
            Column(Modifier.graphicsLayer { alpha = text.value; translationY = (1 - text.value) * 22.dp.toPx() }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Tamat", color = Color.White, fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.8).sp)
                Text(title, color = Gold, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                Text("$line\nTerima kasih sudah menonton sampai akhir.", color = Soft, fontSize = 14.5.sp, lineHeight = 22.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                Row(Modifier.padding(top = 26.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                    if (onShare != null) Pill("Bagikan", Gold, Ink, Modifier.weight(1f), onShare)
                    Pill("Lihat infonya", Color(0xFF222C3C), Color.White, Modifier.weight(1f), onInfo)
                }
                Text("Tutup", color = Soft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp).clip(CircleShape).clickable(onClick = onClose).padding(horizontal = 24.dp, vertical = 12.dp))
            }
        }
    }
}

@Composable
private fun Pill(text: String, back: Color, ink: Color, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(modifier.heightIn(min = 48.dp).clip(CircleShape).background(back).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), Alignment.Center) { Text(text, color = ink, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }

/**
 * Ulang tahun karakter di Beranda: judul, hadiah, dan deretan kartunya ([cards], milik HP dan PC masing-masing). Maskotnya berdiri di tepi atas.
 * [gift] = koin yang bisa diambil, 0 = tanpa hadiah.
 */
@Composable
internal fun BirthdayShelf(title: String, date: String, gift: Int, busy: Boolean, onTake: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier, mascot: @Composable () -> Unit, cards: @Composable () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Box(modifier.fillMaxWidth()) {
        // tanpa dipotong mengikuti bentuknya, supaya telinga maskot boleh melewati tepi atas
        Column(Modifier.padding(top = 26.dp).fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF5A2A4C), Color(0xFF2B2138), Color(0xFF161C28))), shape).border(1.dp, Color(0x2EFF9CC2), shape).padding(bottom = 16.dp)) {
            Box(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(start = 18.dp, top = 16.dp, end = 146.dp, bottom = 12.dp).heightIn(min = 76.dp), Arrangement.spacedBy(2.dp)) {
                    if (date.isNotEmpty()) Text(date, color = Color(0xFFFFB3CF), fontSize = 12.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(title, color = Color.White, fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)
                    if (gift > 0) Box(Modifier.padding(top = 8.dp).clip(CircleShape).background(Gold).clickable(enabled = !busy, onClick = onTake).padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(if (busy) "Mengambil…" else "Ambil $gift koin", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
                // berdiri tepat di atas deretan kartu, setinggi apa pun tulisannya
                Box(Modifier.matchParentSize().padding(end = 32.dp), Alignment.BottomEnd) { Box(Modifier.wrapContentSize(Alignment.BottomEnd, unbounded = true).size(124.dp)) { mascot() } }
            }
            cards()
        }
        // silang kecil di pojok; tempat ketuknya tetap 40 dp
        Canvas(Modifier.align(Alignment.TopEnd).padding(top = 26.dp).size(40.dp).clip(CircleShape).clickable(onClickLabel = "Tutup", onClick = onClose).padding(14.dp)) {
            val w = 1.8.dp.toPx()
            drawLine(Soft, Offset.Zero, Offset(size.width, size.height), w); drawLine(Soft, Offset(size.width, 0f), Offset(0f, size.height), w)
        }
    }
}

/** Satu karakter di [BirthdayShelf]. [watched] = animenya ada di riwayat tontonan. */
@Composable
internal fun BirthdayCard(name: String, show: String, watched: Boolean, onOpen: () -> Unit, modifier: Modifier = Modifier, photo: @Composable () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.clip(shape).clickable(onClick = onOpen)) {
        Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(shape).background(Color(0xFF2A3344))) {
            photo()
            if (watched) Text("Kamu tonton", color = Ink, fontSize = 10.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.align(Alignment.BottomStart).padding(7.dp).clip(CircleShape).background(Gold).padding(horizontal = 8.dp, vertical = 3.dp))
        }
        Column(Modifier.padding(start = 3.dp, end = 3.dp, top = 8.dp, bottom = 4.dp), Arrangement.spacedBy(1.dp)) {
            Text(name, color = Color.White, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(show, color = Soft, fontSize = 11.5.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
